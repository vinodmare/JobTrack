package com.jobtrack.jobs.source;

import io.netty.channel.ChannelOption;
import java.time.Duration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.web.reactive.function.client.ExchangeStrategies;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;

@Configuration
public class JobSourceWebClientConfiguration {
    @Bean
    WebClient jobSourceWebClient() {
        HttpClient client = HttpClient.create()
                .option(ChannelOption.CONNECT_TIMEOUT_MILLIS, 4_000)
                .responseTimeout(Duration.ofSeconds(8));
        ExchangeStrategies strategies = ExchangeStrategies.builder()
                .codecs(codecs -> codecs.defaultCodecs().maxInMemorySize(2 * 1024 * 1024))
                .build();
        return WebClient.builder().clientConnector(new ReactorClientHttpConnector(client))
                .exchangeStrategies(strategies)
                .defaultHeader("User-Agent", "JobTrack-personal-job-search/1.0")
                .build();
    }
}
