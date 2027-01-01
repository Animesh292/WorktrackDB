package com.myapp.worktrack_backend.registration.dto;

import java.time.LocalDate;

/** Work items created and completed in the week that starts on this Monday. */
public record WeekFiguresDTO(LocalDate weekStart, long created, long completed) {}
