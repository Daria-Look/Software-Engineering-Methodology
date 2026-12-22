package ru.casebook.dims.audit;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import ru.casebook.dims.api.PageResult;

@RestController
class AuditController {
    private final AuditService audit;

    AuditController(AuditService audit) {
        this.audit = audit;
    }

    @GetMapping("/api/admin/audit")
    PageResult<AuditService.Entry> list(@RequestParam(required = false) Long actorId,
                                        @RequestParam(required = false) String objectType,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "25") int size) {
        return audit.search(actorId, objectType, page, size);
    }
}
