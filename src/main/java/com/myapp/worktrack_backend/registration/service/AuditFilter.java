package com.myapp.worktrack_backend.registration.service;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.BindParam;

import java.time.LocalDateTime;

/** Optional criteria for the audit log. Null or blank means "any". Times are those of the server, from is included and before is not. */
public record AuditFilter(
        @BindParam("q") String project,
        Long projectId,
        Integer workspaceId,
        String deptId,
        String entityType,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime from,
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime before
) {}
