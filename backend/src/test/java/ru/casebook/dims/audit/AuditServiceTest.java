package ru.casebook.dims.audit;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import ru.casebook.dims.api.ApiException;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;

class AuditServiceTest {
    private final AuditRepository logs = mock();
    private final AuditService audit = new AuditService(logs, CLOCK);

    @Test
    void savesTheActorObjectTimeAndOptionalDetails() {
        var details = Map.<String, Object>of("to", "CLOSED");
        audit.record(4L, "LOGIN", "USER", 4L);
        audit.record(4L, "CASE_STATUS_CHANGED", "CASE", 9L, details);

        var entries = ArgumentCaptor.forClass(AuditLog.class);
        verify(logs, times(2)).save(entries.capture());
        var saved = entries.getAllValues();
        assertThat(saved.get(0)).extracting("actorId", "action", "objectId", "details")
                .containsExactly(4L, "LOGIN", 4L, Map.of());
        assertThat(saved.get(1)).extracting("objectType", "objectId", "occurredAt", "details")
                .containsExactly("CASE", 9L, NOW, details);
    }

    @Test
    void neverSilentlyDropsAnAuditFailure() {
        when(logs.save(any())).thenThrow(new IllegalStateException("write failed"));
        assertThatThrownBy(() -> audit.record(1L, "LOGIN", "USER", 1L)).hasMessage("write failed");
    }

    @Test
    void returnsTheFilteredPageWithItsTotal() {
        var page = PageRequest.of(1, 25);
        var entry = new AuditEntry(9, 4L, "Иван", "LOGIN", "USER", 4L, NOW, Map.of());
        when(logs.search(4L, "USER", page)).thenReturn(new PageImpl<>(List.of(entry), page, 26));
        var result = audit.search(4L, "USER", 1, 25);
        assertThat(result.items()).containsExactly(entry);
        assertThat(result.total()).isEqualTo(26);
        assertThat(result.page()).isOne();
    }

    @Test
    void refusesInvalidPageSizesAndOffsetsBeforeQuerying() {
        assertThatThrownBy(() -> audit.search(null, "", 0, 101)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> audit.search(null, "", Integer.MAX_VALUE, 2)).isInstanceOf(ApiException.class);
        verifyNoInteractions(logs);
    }
}
