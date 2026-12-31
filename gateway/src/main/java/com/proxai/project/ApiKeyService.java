package com.proxai.project;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.proxai.common.RandomToken;
import com.proxai.common.RefusedException;
import com.proxai.common.Sha256;
import com.proxai.security.Caller;

@Service
public class ApiKeyService {

    public static final String PREFIX = "pxai_";

    private final ApiKeyRepository apiKeys;

    public ApiKeyService(ApiKeyRepository apiKeys) {
        this.apiKeys = apiKeys;
    }

    /** Returns the key itself. This is the only time it can be seen, because we store only its hash. */
    public String create(long projectId, String name) {
        String key = PREFIX + RandomToken.create();
        apiKeys.save(projectId, name, Sha256.hash(key));
        return key;
    }

    public Caller find(String key) {
        return apiKeys.findActiveByHash(Sha256.hash(key))
                .orElseThrow(() -> new RefusedException(HttpStatus.UNAUTHORIZED, "This API key is not valid"));
    }
}
