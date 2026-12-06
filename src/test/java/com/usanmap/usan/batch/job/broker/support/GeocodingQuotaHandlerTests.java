package com.usanmap.usan.batch.job.broker.support;

import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.batch.core.*;

import java.nio.file.*;
import java.util.*;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class GeocodingQuotaHandlerTests {
    @TempDir Path temp;

    private BatchExcelProps props() {
        var props = new BatchExcelProps();
        props.setHeaderRows(1);
        props.setArchive(temp.resolve("archive").toString());
        return props;
    }

    private Path workbook() throws Exception {
        Path input = temp.resolve("input.xlsx");
        try (var wb = new XSSFWorkbook(); var out = Files.newOutputStream(input)) {
            var sheet = wb.createSheet("data");
            sheet.createRow(0).createCell(0).setCellValue("header");
            sheet.createRow(2).createCell(0).setCellValue("committed");
            sheet.createRow(5).createCell(0).setCellValue("rolled back");
            sheet.createRow(6).createCell(0).setCellValue("quota row");
            sheet.createRow(7).createCell(0).setCellValue("unread");
            wb.write(out);
        }
        return input;
    }

    private List<String> values(Path file) throws Exception {
        try (var wb = new XSSFWorkbook(file.toFile())) {
            List<String> result = new ArrayList<>();
            wb.getSheetAt(0).forEach(row -> result.add(row.getCell(0).getStringCellValue()));
            return result;
        }
    }

    @Test
    void splitsAtPhysicalCommittedRowAndPreservesHeadersAndOriginal() throws Exception {
        Path source = workbook();
        byte[] original = Files.readAllBytes(source);
        var result = new BrokerExcelSplitter(props()).splitCommitted(source, 3);
        assertThat(values(result.completed())).containsExactly("header", "committed");
        assertThat(values(source)).containsExactly("header", "rolled back", "quota row", "unread");
        try (var backups = Files.list(temp.resolve("archive/quota-originals"))) {
            assertThat(Files.readAllBytes(backups.findFirst().orElseThrow())).isEqualTo(original);
        }
    }

    @Test
    void zeroCommittedRowsLeavesInputUntouched() throws Exception {
        Path source = workbook();
        byte[] original = Files.readAllBytes(source);
        var result = new BrokerExcelSplitter(props()).splitCommitted(source, 0);
        assertThat(result.completed()).isNull();
        assertThat(Files.readAllBytes(source)).isEqualTo(original);
        assertThat(temp.resolve("archive")).doesNotExist();
    }

    @Test
    void publishesNoPartialOutputWhenArchiveCannotBeWritten() throws Exception {
        Path source = workbook();
        byte[] original = Files.readAllBytes(source);
        Files.createFile(temp.resolve("archive"));
        assertThatThrownBy(() -> new BrokerExcelSplitter(props()).splitCommitted(source, 3)).isInstanceOf(Exception.class);
        assertThat(Files.readAllBytes(source)).isEqualTo(original);
    }

    @Test
    void preservesFilesAndPropagatesPreservationFailure() throws Exception {
        Path source = workbook();
        var execution = new JobExecution(1L, new JobParametersBuilder()
                .addString("inputFile", source.toString()).toJobParameters());
        execution.createStepExecution("step").getExecutionContext().putInt(FailedExcelHandler.LAST_COMMITTED_ROW, 3);
        new GeocodingQuotaHandler(new BrokerExcelSplitter(props())).handle(execution);
        assertThat(values(source)).containsExactly("header", "rolled back", "quota row", "unread");

        var splitter = mock(BrokerExcelSplitter.class);
        when(splitter.splitCommitted(source, 3)).thenThrow(new java.io.IOException("disk error"));
        assertThatThrownBy(() -> new GeocodingQuotaHandler(splitter).handle(execution))
                .isInstanceOf(IllegalStateException.class);
    }
}
