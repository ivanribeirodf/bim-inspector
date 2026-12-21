package br.com.biminspector.storage;

import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import software.amazon.awssdk.core.exception.SdkException;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.http.ContentStreamProvider;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Exception;

/**
 * Grava e remove objetos no bucket configurado. O bucket é criado na primeira gravação,
 * se ainda não existir, para o backend subir mesmo com o armazenamento fora do ar.
 */
@Component
public class ObjectStorage {

    private static final Logger log = LoggerFactory.getLogger(ObjectStorage.class);

    private final S3Client s3;
    private final String bucket;
    private volatile boolean bucketReady;

    public ObjectStorage(S3Client s3, StorageProperties properties) {
        this.s3 = s3;
        this.bucket = properties.bucket();
    }

    public String bucket() {
        return bucket;
    }

    /**
     * Envia o conteúdo para a chave indicada. O tamanho precisa ser exato, porque o S3 exige
     * o Content-Length antes do corpo. O provedor pode ser chamado mais de uma vez (assinatura
     * e novas tentativas), e cada chamada deve abrir o conteúdo desde o início.
     */
    public void put(String key, ContentStreamProvider content, long size, String contentType,
            Map<String, String> metadata) {
        ensureBucket();
        try {
            s3.putObject(request -> request
                            .bucket(bucket)
                            .key(key)
                            .contentType(contentType)
                            .contentLength(size)
                            .metadata(metadata),
                    RequestBody.fromContentProvider(content, size, contentType));
        } catch (SdkException e) {
            throw new StorageException("Não foi possível gravar o arquivo no armazenamento", e);
        }
    }

    /** Remove o objeto. Falhas só são registradas, para não mascarar o erro original. */
    public void deleteQuietly(String key) {
        try {
            s3.deleteObject(request -> request.bucket(bucket).key(key));
        } catch (SdkException e) {
            log.warn("Não foi possível remover o objeto {} do bucket {}", key, bucket, e);
        }
    }

    void ensureBucket() {
        if (bucketReady) {
            return;
        }
        synchronized (this) {
            if (bucketReady) {
                return;
            }
            try {
                try {
                    s3.headBucket(request -> request.bucket(bucket));
                } catch (NoSuchBucketException e) {
                    createBucket();
                } catch (S3Exception e) {
                    if (e.statusCode() != 404) {
                        throw e;
                    }
                    createBucket();
                }
            } catch (SdkException e) {
                throw new StorageException("Armazenamento de objetos indisponível", e);
            }
            bucketReady = true;
        }
    }

    private void createBucket() {
        log.info("Criando o bucket {}", bucket);
        try {
            s3.createBucket(request -> request.bucket(bucket));
        } catch (BucketAlreadyOwnedByYouException ignored) {
            // Outra instância criou ao mesmo tempo.
        }
    }
}
