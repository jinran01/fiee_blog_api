package com.fiee.blog.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.elasticsearch.client.ClientConfiguration;
import org.springframework.data.elasticsearch.client.elc.ElasticsearchConfiguration;
import org.springframework.boot.ssl.SslBundles;

@Configuration
public class ElasticsearchConfig extends ElasticsearchConfiguration {


    private final SslBundles sslBundles;

    public ElasticsearchConfig(SslBundles sslBundles) {
        this.sslBundles = sslBundles;
    }


    @Override
    public ClientConfiguration clientConfiguration() {

        return ClientConfiguration.builder()
                .connectedTo("localhost:9200")
                .usingSsl(
                    sslBundles.getBundle("elastic")
                            .createSslContext()
                )
                .withBasicAuth(
                    "elastic",
                    "_gmXBDTbvn5_xM14Slkp"
                )
                .build();
    }
}