package org.example.controller;

import org.example.model.CommonModel;
import org.example.polling.PollingService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.List;

@RestController
public class DataController {
    private final PollingService polling;

    public DataController(PollingService polling) {
        this.polling = polling;
    }

    @GetMapping("/data")
    public List<CommonModel> data(@RequestParam(required = false) String source) throws IOException {
        return polling.readData(source);
    }
}
