package com.college.events.controller;

import com.college.events.dto.AttendanceRequest;
import com.college.events.dto.CertificateFile;
import com.college.events.dto.PageResponse;
import com.college.events.dto.RegistrationResponse;
import com.college.events.entity.RegistrationStatus;
import com.college.events.security.AppUserDetails;
import com.college.events.service.RegistrationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@Tag(name = "Registrations")
public class RegistrationController {

    private final RegistrationService registrationService;

    public RegistrationController(RegistrationService registrationService) {
        this.registrationService = registrationService;
    }

    @PostMapping("/events/{eventId}/registrations")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Register for an event (starts as PENDING; capacity is enforced)")
    public RegistrationResponse register(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long eventId) {
        return registrationService.register(me, eventId);
    }

    @GetMapping("/events/{eventId}/my-registration")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "The student's own registration for an event (204 if none)")
    public ResponseEntity<RegistrationResponse> myRegistration(@AuthenticationPrincipal AppUserDetails me,
                                                               @PathVariable Long eventId) {
        return registrationService.findMine(me, eventId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/events/{eventId}/registrations")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    @Operation(summary = "Registrations of an event (its organizer or an admin)")
    public PageResponse<RegistrationResponse> forEvent(@AuthenticationPrincipal AppUserDetails me,
                                                       @PathVariable Long eventId,
                                                       @RequestParam(required = false) RegistrationStatus status,
                                                       @RequestParam(defaultValue = "0") int page,
                                                       @RequestParam(defaultValue = "10") int size) {
        return registrationService.listForEvent(me, eventId, status, page, size);
    }

    @GetMapping("/registrations/mine")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "The logged-in student's registrations")
    public PageResponse<RegistrationResponse> mine(@AuthenticationPrincipal AppUserDetails me,
                                                   @RequestParam(required = false) RegistrationStatus status,
                                                   @RequestParam(defaultValue = "0") int page,
                                                   @RequestParam(defaultValue = "10") int size) {
        return registrationService.listMine(me, status, page, size);
    }

    @PostMapping("/registrations/{id}/cancel")
    @PreAuthorize("hasRole('STUDENT')")
    @Operation(summary = "Cancel your own registration before the event starts")
    public RegistrationResponse cancel(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return registrationService.cancel(me, id);
    }

    @PatchMapping("/registrations/{id}/attendance")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    @Operation(summary = "Mark attendance once the event has started")
    public RegistrationResponse attendance(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                                           @Valid @RequestBody AttendanceRequest request) {
        return registrationService.markAttendance(me, id, request.attended());
    }

    @GetMapping("/registrations/{id}/certificate")
    @Operation(summary = "Download the participation certificate as a PDF")
    public ResponseEntity<byte[]> certificate(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        CertificateFile file = registrationService.certificate(me, id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.content());
    }
}
