package com.myapp.worktrack_backend.registration.controller;

import com.myapp.worktrack_backend.registration.dto.AuditEntryDTO;
import com.myapp.worktrack_backend.registration.dto.PortfolioSummaryDTO;
import com.myapp.worktrack_backend.registration.dto.ProjectHealthDTO;
import com.myapp.worktrack_backend.registration.service.AuditFilter;
import com.myapp.worktrack_backend.registration.service.PortfolioFilter;
import com.myapp.worktrack_backend.registration.service.PortfolioOrder;
import com.myapp.worktrack_backend.registration.service.PortfolioService;
import com.myapp.worktrack_backend.registration.service.RollbackService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Overviews across projects, for every role. Each answer covers the projects the caller can open and no others. */
@RestController
public class PortfolioController {

    private final PortfolioService portfolioService;
    private final RollbackService rollbackService;

    public PortfolioController(PortfolioService portfolioService, RollbackService rollbackService) {
        this.rollbackService = rollbackService;
        this.portfolioService = portfolioService;
    }

    @GetMapping("/portfolio/summary")
    public ResponseEntity<PortfolioSummaryDTO> getPortfolioSummary(@RequestParam(required = false) Integer workspaceId, @RequestParam(required = false) String deptId) {
        return ResponseEntity.ok(portfolioService.getSummary(workspaceId, deptId));
    }

    @GetMapping("/portfolio/projects")
    public ResponseEntity<Page<ProjectHealthDTO>> getPortfolioProjects(@ModelAttribute PortfolioFilter filter,
            @RequestParam(defaultValue = "ATTENTION") PortfolioOrder order, @PageableDefault(size = 20) Pageable pageable) {
        return ResponseEntity.ok(portfolioService.getProjects(filter, order, pageable));
    }

    @GetMapping("/audit-log")
    public ResponseEntity<Page<AuditEntryDTO>> getAuditLog(@ModelAttribute AuditFilter filter, @PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(portfolioService.getAuditLog(filter, pageable));
    }

    @PostMapping("/audit-log/{entryId}/rollback")
    public ResponseEntity<Void> rollBack(@PathVariable Long entryId) {
        rollbackService.rollBack(entryId);
        return ResponseEntity.noContent().build();
    }
}
