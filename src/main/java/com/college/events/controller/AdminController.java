package com.college.events.controller;

import com.college.events.dto.AdminCreateUserRequest;
import com.college.events.dto.EventResponse;
import com.college.events.dto.PageResponse;
import com.college.events.dto.RegistrationResponse;
import com.college.events.dto.RejectRequest;
import com.college.events.dto.UserResponse;
import com.college.events.entity.EventStatus;
import com.college.events.entity.RegistrationStatus;
import com.college.events.security.AppUserDetails;
import com.college.events.service.EventService;
import com.college.events.service.RegistrationService;
import com.college.events.service.UserService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
@PreAuthorize("hasRole('ADMIN')")
@Tag(name = "Administration")
public class AdminController {

    private final EventService eventService;
    private final RegistrationService registrationService;
    private final UserService userService;

    public AdminController(EventService eventService, RegistrationService registrationService,
                           UserService userService) {
        this.eventService = eventService;
        this.registrationService = registrationService;
        this.userService = userService;
    }

    @GetMapping("/events")
    @Operation(summary = "All events, filter by status (use PENDING_APPROVAL for the approval queue)")
    public PageResponse<EventResponse> events(@RequestParam(required = false) EventStatus status,
                                              @RequestParam(required = false) String keyword,
                                              @RequestParam(defaultValue = "0") int page,
                                              @RequestParam(defaultValue = "10") int size) {
        return eventService.searchAll(status, keyword, page, size);
    }

    @PostMapping("/events/{id}/approve")
    @Operation(summary = "Approve an event: it becomes PUBLISHED")
    public EventResponse approveEvent(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return eventService.approve(me, id);
    }

    @PostMapping("/events/{id}/reject")
    @Operation(summary = "Reject an event with a reason")
    public EventResponse rejectEvent(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                                     @Valid @RequestBody RejectRequest request) {
        return eventService.reject(me, id, request.reason());
    }

    @GetMapping("/registrations")
    @Operation(summary = "All registrations, filter by status (use PENDING for the approval queue)")
    public PageResponse<RegistrationResponse> registrations(@RequestParam(required = false) RegistrationStatus status,
                                                            @RequestParam(defaultValue = "0") int page,
                                                            @RequestParam(defaultValue = "10") int size) {
        return registrationService.listAll(status, page, size);
    }

    @PostMapping("/registrations/{id}/approve")
    @Operation(summary = "Approve a pending registration")
    public RegistrationResponse approveRegistration(@AuthenticationPrincipal AppUserDetails me,
                                                    @PathVariable Long id) {
        return registrationService.approve(me, id);
    }

    @PostMapping("/registrations/{id}/reject")
    @Operation(summary = "Reject a pending registration with a reason (releases the seat)")
    public RegistrationResponse rejectRegistration(@AuthenticationPrincipal AppUserDetails me,
                                                   @PathVariable Long id,
                                                   @Valid @RequestBody RejectRequest request) {
        return registrationService.reject(me, id, request.reason());
    }

    @GetMapping("/users")
    @Operation(summary = "List users")
    public PageResponse<UserResponse> users(@RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return userService.list(page, size);
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    @Operation(summary = "Create a user with any role (e.g. an organizer or another admin)")
    public UserResponse createUser(@Valid @RequestBody AdminCreateUserRequest request) {
        return userService.createByAdmin(request);
    }
}
