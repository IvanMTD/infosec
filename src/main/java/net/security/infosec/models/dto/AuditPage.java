package net.security.infosec.models.dto;

import lombok.Data;
import net.security.infosec.models.entity.AuditLog;

import java.util.List;

@Data
public class AuditPage {
    private final List<AuditLog> logs;
    private final long total;
    private final int page;
    private final int size;

    public int getTotalPages() {
        return size <= 0 ? 0 : (int) Math.ceil((double) total / size);
    }

    public boolean isHasPrev() {
        return page > 0;
    }

    public boolean isHasNext() {
        return page + 1 < getTotalPages();
    }

    public int getPrevPage() {
        return Math.max(0, page - 1);
    }

    public int getNextPage() {
        return page + 1;
    }
}
