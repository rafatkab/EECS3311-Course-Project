package com.eecs3311.backend.planning;

import org.springframework.web.bind.annotation.*;
import java.security.Principal;
import java.time.Instant;
import java.util.UUID;

@RestController
public class CalendarController {
    private final CalendarService service;
    public CalendarController(CalendarService service) { this.service=service; }
    @GetMapping("/api/calendar") public CalendarService.State view(Principal user,@RequestParam Instant from,@RequestParam Instant to,@RequestParam(required=false) UUID course) {
        return service.view(user.getName(),from,to,course);
    }
    @PostMapping("/api/calendar/events") public CalendarEvent add(Principal user,@RequestBody CalendarService.Input input) { return service.add(user.getName(),input); }
    @DeleteMapping("/api/calendar/events/{event}") public void remove(Principal user,@PathVariable UUID event) { service.remove(user.getName(),event); }
}
