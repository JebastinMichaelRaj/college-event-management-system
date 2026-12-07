package com.college.events.controller;

import com.college.events.dto.EventRequest;
import com.college.events.dto.EventResponse;
import com.college.events.dto.PageResponse;
import com.college.events.entity.EventCategory;
import com.college.events.entity.EventStatus;
import com.college.events.security.AppUserDetails;
import com.college.events.service.EventService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/events")
@Tag(name = "Events")
public class EventController {

    private final EventService eventService;

    public EventController(EventService eventService) {
        this.eventService = eventService;
    }

    @GetMapping
    @Operation(summary = "Search published events (keyword, category, date range, pagination)")
    public PageResponse<EventResponse> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) EventCategory category,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "false") boolean includePast,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "9") int size) {
        return eventService.searchPublished(keyword, category, from, to, includePast, page, size);
    }

    @GetMapping("/mine")
    @PreAuthorize("hasRole('ORGANIZER')")
    @Operation(summary = "Events created by the logged-in organizer (any status)")
    public PageResponse<EventResponse> mine(@AuthenticationPrincipal AppUserDetails me,
                                            @RequestParam(required = false) EventStatus status,
                                            @RequestParam(required = false) String keyword,
                                            @RequestParam(defaultValue = "0") int page,
                                            @RequestParam(defaultValue = "10") int size) {
        return eventService.searchMine(me, status, keyword, page, size);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one event (unpublished events are visible to their organizer and admins only)")
    public EventResponse get(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return eventService.get(me, id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasRole('ORGANIZER')")
    @Operation(summary = "Create an event as a draft")
    public EventResponse create(@AuthenticationPrincipal AppUserDetails me, @Valid @RequestBody EventRequest request) {
        return eventService.create(me, request);
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ORGANIZER')")
    @Operation(summary = "Edit a draft or rejected event (it returns to DRAFT)")
    public EventResponse update(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id,
                                @Valid @RequestBody EventRequest request) {
        return eventService.update(me, id, request);
    }

    @PostMapping("/{id}/submit")
    @PreAuthorize("hasRole('ORGANIZER')")
    @Operation(summary = "Publish request: send a draft to the administrators for approval")
    public EventResponse submit(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return eventService.submit(me, id);
    }

    @PostMapping("/{id}/cancel")
    @PreAuthorize("hasAnyRole('ORGANIZER','ADMIN')")
    @Operation(summary = "Cancel an upcoming event (also cancels its active registrations)")
    public EventResponse cancel(@AuthenticationPrincipal AppUserDetails me, @PathVariable Long id) {
        return eventService.cancel(me, id);
    }
}
