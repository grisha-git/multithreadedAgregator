package org.example.controller;

import org.example.polling.PollingService;
import org.example.polling.PollingStatus;
import org.example.polling.StartPollingRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/polling")
public class PollingController {
    private final PollingService polling;

    public PollingController(PollingService polling) {
        this.polling = polling;
    }

    @PostMapping("/start")
    public PollingStatus start(@RequestBody(required = false) StartPollingRequest request) {
        return polling.start(request);
    }

    @PostMapping("/stop")
    public PollingStatus stop() {
        return polling.stop();
    }

    @GetMapping("/status")
    public PollingStatus status() {
        return polling.status();
    }
}
