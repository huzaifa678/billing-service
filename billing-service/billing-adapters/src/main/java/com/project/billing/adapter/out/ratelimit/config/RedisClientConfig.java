package com.project.billing.adapter.out.ratelimit.config;

import io.lettuce.core.RedisClient;
import io.lettuce.core.RedisCredentials;
import io.lettuce.core.RedisCredentialsProvider;
import io.lettuce.core.RedisURI;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.regions.Region;

@Configuration
public class RedisClientConfig {

    @Value("${spring.data.redis.host}")
    private String redisHost;

    @Value("${spring.data.redis.port}")
    private int redisPort;

    @Value("${spring.data.redis.ssl.enabled:false}")
    private boolean redisSslEnabled;

    @Value("${spring.data.redis.username:}")
    private String redisUsername;

    @Value("${spring.data.redis.elasticache.region:${AWS_REGION:us-east-1}}")
    private String awsRegion;

    @Value("${spring.data.redis.elasticache.replication-group-id:}")
    private String replicationGroupId;

    @Bean(destroyMethod = "shutdown")
    public RedisClient redisClient() {
        RedisURI uri = RedisURI.builder()
                .withHost(redisHost)
                .withPort(redisPort)
                .withSsl(redisSslEnabled)
                .build();

        if (!redisUsername.isBlank()) {
            AwsCredentialsProvider credentials = DefaultCredentialsProvider.create();
            ElastiCacheIamAuthTokenGenerator tokenGenerator =
                    new ElastiCacheIamAuthTokenGenerator(credentials);
            Region region = Region.of(awsRegion);
            String cacheName = resolveCacheName();

            uri.setCredentialsProvider(RedisCredentialsProvider.from(() ->
                    RedisCredentials.just(
                            redisUsername,
                            tokenGenerator.generate(cacheName, redisUsername, region))));
        }

        return RedisClient.create(uri);
    }

    /**
     * The IAM token must be signed for the replication-group id, not the DNS endpoint.
     * Prefer the explicit property; otherwise derive it from the endpoint host, e.g.
     * {@code master.saas-redis.<id>.<region>.cache.amazonaws.com -> saas-redis}.
     */
    private String resolveCacheName() {
        if (!replicationGroupId.isBlank()) {
            return replicationGroupId;
        }
        String[] labels = redisHost.split("\\.");
        if (labels.length == 0) {
            return redisHost;
        }
        String first = labels[0];
        boolean hasEndpointPrefix =
                first.equals("master") || first.equals("replica") || first.equals("clustercfg");
        if (hasEndpointPrefix && labels.length > 1) {
            return labels[1];
        }
        return first;
    }
}
