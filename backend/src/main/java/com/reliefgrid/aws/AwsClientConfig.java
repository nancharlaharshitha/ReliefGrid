package com.reliefgrid.aws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.sns.SnsClient;
import software.amazon.awssdk.services.sqs.SqsClient;

/**
 * AWS SDK v2 clients using DefaultCredentialsProvider (EC2 IAM instance role, env vars, or shared profile).
 * No AWS access keys or secrets are ever hardcoded.
 */
@Configuration
@ConditionalOnProperty(prefix = "reliefgrid.aws", name = "enabled", havingValue = "true")
public class AwsClientConfig {
    private static final Logger log = LoggerFactory.getLogger(AwsClientConfig.class);

    @Bean
    S3Client s3Client(AwsProperties props) {
        log.info("Initializing AWS S3Client for region {}", props.getRegion());
        return S3Client.builder()
            .region(Region.of(props.getRegion()))
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
    }

    @Bean
    S3Presigner s3Presigner(AwsProperties props) {
        return S3Presigner.builder()
            .region(Region.of(props.getRegion()))
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
    }

    @Bean
    SqsClient sqsClient(AwsProperties props) {
        log.info("Initializing AWS SqsClient for region {}", props.getRegion());
        return SqsClient.builder()
            .region(Region.of(props.getRegion()))
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
    }

    @Bean
    SnsClient snsClient(AwsProperties props) {
        log.info("Initializing AWS SnsClient for region {}", props.getRegion());
        return SnsClient.builder()
            .region(Region.of(props.getRegion()))
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "reliefgrid.aws.cloudwatch", name = "enabled", havingValue = "true")
    CloudWatchClient cloudWatchClient(AwsProperties props) {
        log.info("Initializing AWS CloudWatchClient for region {}", props.getRegion());
        return CloudWatchClient.builder()
            .region(Region.of(props.getRegion()))
            .credentialsProvider(DefaultCredentialsProvider.create())
            .build();
    }
}
