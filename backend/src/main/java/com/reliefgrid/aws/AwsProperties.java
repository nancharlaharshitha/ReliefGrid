package com.reliefgrid.aws;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "reliefgrid.aws")
public class AwsProperties {
    private boolean enabled = false;
    private String region = "ap-south-1";
    private S3 s3 = new S3();
    private Sqs sqs = new Sqs();
    private Sns sns = new Sns();
    private CloudWatch cloudwatch = new CloudWatch();

    public static class S3 {
        private String bucket = "";
        private int presignMinutes = 15;
        public String getBucket() { return bucket; }
        public void setBucket(String bucket) { this.bucket = bucket; }
        public int getPresignMinutes() { return presignMinutes; }
        public void setPresignMinutes(int presignMinutes) { this.presignMinutes = presignMinutes; }
    }

    public static class Sqs {
        private String queueUrl = "";
        public String getQueueUrl() { return queueUrl; }
        public void setQueueUrl(String queueUrl) { this.queueUrl = queueUrl; }
    }

    public static class Sns {
        private String topicArn = "";
        public String getTopicArn() { return topicArn; }
        public void setTopicArn(String topicArn) { this.topicArn = topicArn; }
    }

    public static class CloudWatch {
        private boolean enabled = false;
        private String namespace = "ReliefGrid";
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getNamespace() { return namespace; }
        public void setNamespace(String namespace) { this.namespace = namespace; }
    }

    public boolean isEnabled() { return enabled; }
    public void setEnabled(boolean enabled) { this.enabled = enabled; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
    public S3 getS3() { return s3; }
    public void setS3(S3 s3) { this.s3 = s3; }
    public Sqs getSqs() { return sqs; }
    public void setSqs(Sqs sqs) { this.sqs = sqs; }
    public Sns getSns() { return sns; }
    public void setSns(Sns sns) { this.sns = sns; }
    public CloudWatch getCloudwatch() { return cloudwatch; }
    public void setCloudwatch(CloudWatch cloudwatch) { this.cloudwatch = cloudwatch; }
}
