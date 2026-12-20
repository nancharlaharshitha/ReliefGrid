package com.reliefgrid.aws;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.services.cloudwatch.CloudWatchClient;
import software.amazon.awssdk.services.cloudwatch.model.MetricDatum;
import software.amazon.awssdk.services.cloudwatch.model.PutMetricDataRequest;
import software.amazon.awssdk.services.cloudwatch.model.StandardUnit;

@Service
public class CloudWatchMetricsService {
    private static final Logger log = LoggerFactory.getLogger(CloudWatchMetricsService.class);

    private final AwsProperties props;
    private final CloudWatchClient client;

    public CloudWatchMetricsService(AwsProperties props, ObjectProvider<CloudWatchClient> clientProvider) {
        this.props = props;
        this.client = clientProvider.getIfAvailable();
    }

    public void recordCount(String metricName, double value) {
        if (!isCloudWatchActive()) {
            log.debug("[LOCAL-METRIC] {}={} (namespace={})", metricName, value, props.getCloudwatch().getNamespace());
            return;
        }
        try {
            client.putMetricData(PutMetricDataRequest.builder()
                .namespace(props.getCloudwatch().getNamespace())
                .metricData(MetricDatum.builder()
                    .metricName(metricName)
                    .unit(StandardUnit.COUNT)
                    .value(value)
                    .build())
                .build());
        } catch (Exception ex) {
            log.warn("Failed to publish CloudWatch metric {}: {}", metricName, ex.getMessage());
        }
    }

    public boolean isCloudWatchActive() {
        return props.isEnabled() && props.getCloudwatch().isEnabled() && client != null;
    }
}
