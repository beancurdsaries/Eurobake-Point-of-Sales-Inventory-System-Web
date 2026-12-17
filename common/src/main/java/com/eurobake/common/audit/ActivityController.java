package com.eurobake.common.audit;

import com.eurobake.common.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;

/** Every service exposes its own trail under its API prefix, for example {@code /api/sales/activity}. */
@RestController
@RequestMapping("${eurobake.api-prefix}/activity")
public class ActivityController {

    public record ActivityView(Long id, String actor, String activity, Instant createdAt) {
    }

    private final ActivityLogRepository logs;

    public ActivityController(ActivityLogRepository logs) {
        this.logs = logs;
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Transactional(readOnly = true)
    @Operation(summary = "Recent activity recorded by this service, newest first")
    public PageResponse<ActivityView> recent(@RequestParam(defaultValue = "0") int page,
                                             @RequestParam(defaultValue = "50") int size) {
        PageRequest request = PageRequest.of(Math.max(page, 0), Math.min(Math.max(size, 1), 200));
        return PageResponse.of(logs.findAllByOrderByCreatedAtDescIdDesc(request),
                log -> new ActivityView(log.getId(), log.getActor(), log.getActivity(), log.getCreatedAt()));
    }
}
