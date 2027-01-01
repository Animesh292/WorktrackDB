package com.myapp.worktrack_backend.registration.repository.projection;

import com.myapp.worktrack_backend.registration.entity.Project;
import com.myapp.worktrack_backend.registration.entity.ProjectMemberRole;

public interface MyProjectProjection {
    Project getProject();
    ProjectMemberRole getRole();
}
