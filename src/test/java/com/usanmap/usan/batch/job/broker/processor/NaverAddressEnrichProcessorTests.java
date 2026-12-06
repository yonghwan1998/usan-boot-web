package com.usanmap.usan.batch.job.broker.processor;

import com.usanmap.usan.batch.job.broker.reader.BrokerRow;
import com.usanmap.usan.batch.job.broker.support.BrokerErrorCollector;
import com.usanmap.usan.client.GeocodingQuotaExceededException;
import com.usanmap.usan.client.NaverGeocodeClient;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Mono;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class NaverAddressEnrichProcessorTests {
    @Test
    void propagatesQuotaButKeepsOrdinaryErrorsAsErrorRows() {
        var client = mock(NaverGeocodeClient.class);
        var errors = new BrokerErrorCollector();
        var processor = new NaverAddressEnrichProcessor(client, errors);
        var row = BrokerRow.builder().address("서울").build();
        when(client.geocode("서울")).thenReturn(Mono.error(new GeocodingQuotaExceededException()));
        assertThatThrownBy(() -> processor.process(row)).isInstanceOf(GeocodingQuotaExceededException.class);
        assertThat(errors.snapshot()).isEmpty();
        when(client.geocode("서울")).thenReturn(Mono.error(new IllegalStateException("temporary error")));
        assertThat(processor.process(row)).isNull();
        assertThat(errors.snapshot()).hasSize(1);
    }
}
