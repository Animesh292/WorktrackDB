package com.myapp.worktrack_backend.registration.service;

/**
 * Which items of all accessible projects a personal list shows. REVIEW: waiting for a review the employee may do.
 * ALL: every item in those projects.
 */
public enum WorkItemScope {
    ASSIGNED,
    REPORTED,
    REVIEW,
    ALL
}
