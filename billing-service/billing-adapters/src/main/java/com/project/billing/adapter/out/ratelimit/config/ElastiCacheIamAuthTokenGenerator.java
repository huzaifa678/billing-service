package com.project.billing.adapter.out.ratelimit.config;

import java.time.Duration;
import java.time.Instant;

import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.signer.Aws4Signer;
import software.amazon.awssdk.auth.signer.params.Aws4PresignerParams;
import software.amazon.awssdk.http.SdkHttpFullRequest;
import software.amazon.awssdk.http.SdkHttpMethod;
import software.amazon.awssdk.regions.Region;

/**
 * Mints a short-lived ElastiCache IAM authentication token.
 *
 * <p>The shared ElastiCache cluster has in-transit encryption and RBAC with IAM auth
 * (the AppCache Crossplane composition provisions each service's user with
 * {@code authenticationMode: {type: iam}}), so a Redis client authenticates not with a
 * static password but with a SigV4-presigned token that acts as the password in
 * {@code AUTH <user> <token>}. The token is a presigned GET for the ElastiCache
 * {@code connect} action, signed for service {@code elasticache}, valid for 15 minutes.
 *
 * <p>Credentials come from the supplied {@link AwsCredentialsProvider} (EKS Pod Identity
 * in-cluster). The pod's IAM role must allow {@code elasticache:Connect} on the user.
 */
public final class ElastiCacheIamAuthTokenGenerator {

    private static final String SERVICE_NAME = "elasticache";
    private static final Duration TOKEN_TTL = Duration.ofSeconds(900);

    private final AwsCredentialsProvider credentialsProvider;
    private final Aws4Signer signer = Aws4Signer.create();

    public ElastiCacheIamAuthTokenGenerator(AwsCredentialsProvider credentialsProvider) {
        this.credentialsProvider = credentialsProvider;
    }

    /**
     * @param cacheName the replication-group id (or serverless cache name) — this is the
     *                  host that gets signed, NOT the DNS endpoint the client connects to
     * @param userId    the ElastiCache RBAC user id, which must equal the AUTH username
     * @param region    the cluster's AWS region
     * @return the presigned token (the signed URL with the scheme stripped)
     */
    public String generate(String cacheName, String userId, Region region) {
        SdkHttpFullRequest request = SdkHttpFullRequest.builder()
                .method(SdkHttpMethod.GET)
                .protocol("https")
                .host(cacheName)
                .encodedPath("/")
                .putRawQueryParameter("Action", "connect")
                .putRawQueryParameter("User", userId)
                .build();

        Aws4PresignerParams params = Aws4PresignerParams.builder()
                .awsCredentials(credentialsProvider.resolveCredentials())
                .signingName(SERVICE_NAME)
                .signingRegion(region)
                .expirationTime(Instant.now().plus(TOKEN_TTL))
                .build();

        SdkHttpFullRequest signed = signer.presign(request, params);

        String url = signed.getUri().toString();
        int schemeEnd = url.indexOf("://");
        return schemeEnd >= 0 ? url.substring(schemeEnd + 3) : url;
    }
}
