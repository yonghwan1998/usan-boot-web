package com.usanmap.usan.batch.job.broker;

import com.usanmap.usan.batch.job.broker.processor.*;
import com.usanmap.usan.batch.job.broker.reader.*;
import com.usanmap.usan.batch.job.broker.support.*;
import com.usanmap.usan.batch.job.broker.writer.BrokerUpsertWriter;
import com.usanmap.usan.client.GeocodingQuotaExceededException;
import com.usanmap.usan.service.BrokerExcelIngestService;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.*;
import org.springframework.batch.core.launch.support.TaskExecutorJobLauncher;
import org.springframework.batch.core.repository.support.JobRepositoryFactoryBean;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.embedded.*;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.file.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GeocodingQuotaBatchTests {
    @TempDir Path temp;

    @Test
    void stopsAllFilesSplitsAtCommittedChunkAndResumesRemainingRows() throws Exception {
        var database = new EmbeddedDatabaseBuilder().generateUniqueName(true).setType(EmbeddedDatabaseType.H2)
                .addScript("classpath:org/springframework/batch/core/schema-h2.sql").build();
        try {
            var props = new BatchExcelProps();
            props.setInbox(temp.toString()); props.setArchive(temp.resolve("archive").toString());
            props.setError(temp.resolve("error").toString()); props.setHeaderRows(1);
            Path source = temp.resolve("a.xlsx");
            try (var wb = new XSSFWorkbook(); var out = Files.newOutputStream(source)) {
                var sheet = wb.createSheet("data");
                sheet.createRow(0).createCell(0).setCellValue("header");
                for (int i = 1; i <= 6; i++) sheet.createRow(i).createCell(0).setCellValue("row" + i);
                wb.write(out);
            }
            Path next = temp.resolve("b.xlsx");
            Files.copy(source, next);
            var tx = new DataSourceTransactionManager(database);
            var factory = new JobRepositoryFactoryBean();
            factory.setDataSource(database); factory.setTransactionManager(tx); factory.afterPropertiesSet();
            var repository = factory.getObject();
            var launcher = new TaskExecutorJobLauncher();
            launcher.setJobRepository(repository); launcher.afterPropertiesSet();
            var config = new BrokerExcelIngestJobConfig();
            ReflectionTestUtils.setField(config, "chunkSize", 2);
            var processor = mock(NaverAddressEnrichProcessor.class);
            List<String> attempted = new ArrayList<>();
            when(processor.process(any())).thenAnswer(call -> {
                BrokerRow row = call.getArgument(0);
                attempted.add(row.getSourceValues().get(0));
                if ("row4".equals(row.getSourceValues().get(0))) throw new GeocodingQuotaExceededException();
                return EnrichedBrokerItem.builder().build();
            });
            var writer = mock(BrokerUpsertWriter.class);
            var reader = config.brokerExcelReader(props, source.toString());
            var step = config.brokerExcelStep(repository, tx, reader, processor, writer,
                    new BrokerErrorCollector(), new ErrorExcelWriter(props), props);
            var job = config.brokerExcelIngestJob(repository, step, new FileMoveUtil(props),
                    new FailedExcelHandler(props), new GeocodingQuotaHandler(new BrokerExcelSplitter(props)));
            assertThatThrownBy(() -> new BrokerExcelIngestService(launcher, job, props).run())
                    .isInstanceOf(GeocodingQuotaExceededException.class);
            assertThat(attempted).containsExactly("row1", "row2", "row3", "row4");
            verify(writer, times(1)).write(any());
            assertThat(values(source)).containsExactly("header", "row3", "row4", "row5", "row6");
            assertThat(values(next)).containsExactly("header", "row1", "row2", "row3", "row4", "row5", "row6");
            Path completed;
            try (var files = Files.list(Path.of(props.getArchive()))) {
                completed = files.filter(Files::isRegularFile).findFirst().orElseThrow();
            }
            assertThat(values(completed)).containsExactly("header", "row1", "row2");

            // 다음 실행은 저장된 미완료 파일의 첫 데이터 행부터 시작한다.
            var resumed = config.brokerExcelReader(props, source.toString());
            resumed.open(new org.springframework.batch.item.ExecutionContext());
            try { assertThat(resumed.read().getSourceValues().get(0)).isEqualTo("row3"); }
            finally { resumed.close(); }

            doReturn(EnrichedBrokerItem.builder().build()).when(processor).process(any());
            var resumeReader = config.brokerExcelReader(props, source.toString());
            var resumeStep = config.brokerExcelStep(repository, tx, resumeReader, processor, writer,
                    new BrokerErrorCollector(), new ErrorExcelWriter(props), props);
            var resumeJob = config.brokerExcelIngestJob(repository, resumeStep, new FileMoveUtil(props),
                    new FailedExcelHandler(props), new GeocodingQuotaHandler(new BrokerExcelSplitter(props)));
            var execution = launcher.run(resumeJob, new JobParametersBuilder()
                    .addString("inputFile", source.toString()).addString("runId", "resume").toJobParameters());
            assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
            assertThat(source).doesNotExist();
            assertThat(values(Path.of(props.getArchive()).resolve("a.xlsx")))
                    .containsExactly("header", "row3", "row4", "row5", "row6");

            Files.copy(next, source);
            doThrow(new IllegalStateException("ordinary failure")).when(processor).process(any());
            var failedReader = config.brokerExcelReader(props, source.toString());
            var failedStep = config.brokerExcelStep(repository, tx, failedReader, processor, writer,
                    new BrokerErrorCollector(), new ErrorExcelWriter(props), props);
            var failedJob = config.brokerExcelIngestJob(repository, failedStep, new FileMoveUtil(props),
                    new FailedExcelHandler(props), new GeocodingQuotaHandler(new BrokerExcelSplitter(props)));
            var ordinaryFailure = launcher.run(failedJob, new JobParametersBuilder()
                    .addString("inputFile", source.toString()).addString("runId", "ordinary").toJobParameters());
            assertThat(ordinaryFailure.getStatus()).isEqualTo(BatchStatus.FAILED);
            assertThat(temp.resolve("error/a.xlsx")).exists();
        } finally { database.shutdown(); }
    }

    private List<String> values(Path path) throws Exception {
        try (var wb = new XSSFWorkbook(path.toFile())) {
            List<String> result = new ArrayList<>();
            wb.getSheetAt(0).forEach(row -> result.add(row.getCell(0).getStringCellValue()));
            return result;
        }
    }
}
