package com.cardsense.spendwise;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestTemplate;

import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;

@SpringBootApplication
public class SpendWiseApplication {

    public static void main(String[] args) {
        SpringApplication.run(SpendWiseApplication.class, args);
    }

    @Bean
    public RestTemplate restTemplate(@Value("${cardvault.connect.timeout}") Duration connectTimeout,
                                     @Value("${cardvault.read.timeout}") Duration readTimeout) {
        // Without timeouts, a CardVault that hangs would make SpendWise hang too
        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(connectTimeout)
                .build();
        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(readTimeout);
        return new RestTemplate(requestFactory);
    }

    // The one place the app gets the time from, so tests can set it to any date
    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
