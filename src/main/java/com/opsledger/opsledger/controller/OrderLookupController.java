package com.opsledger.opsledger.controller;

import com.opsledger.opsledger.dto.OrderLookupRequest;
import com.opsledger.opsledger.dto.OrderLookupResponse;
import com.opsledger.opsledger.tools.OrderLookupTool;

import lombok.RequiredArgsConstructor;

import org.springframework.context.annotation.Profile;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/test/tools")
@RequiredArgsConstructor
@Profile("dev")
public class OrderLookupController {

    private final OrderLookupTool orderLookupTool;

    @PostMapping("/order-lookup")
    public OrderLookupResponse lookup(
            @RequestBody OrderLookupRequest request
    ) {

        return orderLookupTool.orderLookup(request);
    }
}