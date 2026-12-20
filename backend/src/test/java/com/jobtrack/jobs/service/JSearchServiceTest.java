package com.jobtrack.jobs.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.jobtrack.jobs.dto.JSearchJob;
import com.jobtrack.matching.service.MatchingService;
import java.net.URI;
import java.time.Clock;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.Mono;

class JSearchServiceTest {
    @Test
    void searchV2ParsesCursorAndHybridListingsAndUsesCursorOnNextPage() {
        AtomicReference<URI> requestedUri = new AtomicReference<>();
        ExchangeFunction exchange = request -> {
            requestedUri.set(request.url());
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .body("""
                            {"data":[{"job_id":"job_123","job_title":"Java Backend Engineer","employer_name":"Acme","job_city":"Bengaluru","job_country":"India","job_apply_link":"https://jobs.example/123","work_arrangement":"hybrid"}],"cursor":"next/token+one"}
                            """)
                    .build());
        };
        MatchingService matching = mock(MatchingService.class);
        when(matching.scoreLiveJobs(eq(9L), anyList())).thenAnswer(call -> call.getArgument(1));
        JSearchService service = new JSearchService(WebClient.builder().exchangeFunction(exchange).build(),
                mock(JSearchRequestQuota.class), matching,
                Clock.systemUTC(), "test-key", "jsearch.p.rapidapi.com", "in");

        var firstPage = service.search(9L, "java developer", "Bengaluru", null, null, null,
                null, null, null, null, "in", null, 1);

        assertThat(firstPage.jobs()).hasSize(1);
        JSearchJob job = firstPage.jobs().getFirst();
        assertThat(job.workArrangement()).isEqualTo("HYBRID");
        assertThat(firstPage.hasMore()).isTrue();
        assertThat(firstPage.nextCursor()).isEqualTo("next/token+one");
        assertThat(requestedUri.get().getPath()).isEqualTo("/search-v2");

        service.search(9L, "java developer", "Bengaluru", null, null, null,
                null, null, null, null, "in", firstPage.nextCursor(), 2);

        assertThat(UriComponentsBuilder.fromUri(requestedUri.get()).build(true).getQueryParams().getFirst("cursor"))
                .isEqualTo("next/token+one");
    }
}
