package com.proxai.project;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import com.proxai.common.RefusedException;
import com.proxai.security.Caller;
import com.proxai.security.Role;

class ApiKeyServiceTest {

    private final ApiKeyRepository repository = mock(ApiKeyRepository.class);
    private final ApiKeyService service = new ApiKeyService(repository);

    @Test
    void storesAHashAndNeverTheKey() {
        String key = service.create(1, "test");

        assertTrue(key.startsWith("pxai_"));
        assertFalse(savedHash().contains(key));
    }

    @Test
    void findsAKeyByItsHash() {
        String key = service.create(1, "test");
        when(repository.findActiveByHash(savedHash())).thenReturn(Optional.of(new Caller(1, Role.APP, "key:5", "website")));

        assertEquals(1, service.find(key).projectId());
        assertThrows(RefusedException.class, () -> service.find(key + "x"));
    }

    @Test
    void makesADifferentKeyEveryTime() {
        assertNotEquals(service.create(1, "a"), service.create(1, "b"));
    }

    private String savedHash() {
        ArgumentCaptor<String> hash = ArgumentCaptor.forClass(String.class);
        verify(repository).save(eq(1L), eq("test"), hash.capture());
        return hash.getValue();
    }
}
