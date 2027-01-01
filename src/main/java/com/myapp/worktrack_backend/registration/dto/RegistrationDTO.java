package com.myapp.worktrack_backend.registration.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Past;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;
import lombok.Data;
import org.hibernate.validator.constraints.UniqueElements;

import java.time.LocalDate;


@Data
public class RegistrationDTO {
    @NotBlank @Size(max = 255) private String firstName;
    @NotBlank @Size(max = 255) private String lastName;
    @NotBlank @Email @Size(max = 255)
    private String workEmail;
    @NotBlank @Size(max = 50) private String phoneNumber;
    @NotBlank @Pattern(regexp = "[A-Za-z].*", message = "must start with a letter") private String gender;
    private String workspace;
    @NotNull
    @Positive
    private Integer workspaceId;

    private String department;
    @NotBlank @Size(max = 5)
    private String departmentId;
    @PositiveOrZero private float experience;
    @NotNull @Past private LocalDate birthDate;
}
