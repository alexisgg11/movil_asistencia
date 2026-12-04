package com.example.asistenciaqr.controller;

import com.example.asistenciaqr.model.legacy.AccessModels.Role;
import com.example.asistenciaqr.model.legacy.AttendanceModels.Entry;
import com.example.asistenciaqr.model.legacy.AttendanceModels.PersonalQr;
import com.example.asistenciaqr.service.AccessService;
import com.example.asistenciaqr.service.AttendanceService;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.http.HttpHeaders.AUTHORIZATION;

@RestController
@RequestMapping("/api/asistencias")
public class AttendanceController {
    private final AccessService access;
    private final AttendanceService attendance;

    public AttendanceController(AccessService access, AttendanceService attendance) {
        this.access = access;
        this.attendance = attendance;
    }

    @PostMapping("/mi-qr")
    public ResponseEntity<PersonalQr> issuePersonalQr(@RequestHeader(value = AUTHORIZATION, required = false) String authorization) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(attendance.issuePersonalQr(access.requireSessionHash(authorization, Role.PERSONA)));
    }

    @GetMapping("/mias")
    public List<Entry> history(@RequestHeader(value = AUTHORIZATION, required = false) String authorization) {
        return attendance.personalHistory(access.require(authorization, Role.PERSONA).dni());
    }

}
