package com.nithingodugu.ecommerce.inventoryservice.controller.admin;

import com.nithingodugu.ecommerce.inventoryservice.domain.enums.InventoryStatus;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventoryResponseDto;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventorySummaryResponseDto;
import com.nithingodugu.ecommerce.inventoryservice.dto.InventoryUpdateRequestDto;
import com.nithingodugu.ecommerce.inventoryservice.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/admin/inventory")
@PreAuthorize("hasRole('ADMIN')")
@RequiredArgsConstructor
public class AdminController {

    private final InventoryService inventoryService;

    @GetMapping
    public Page<InventoryResponseDto> getAllInventory(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) InventoryStatus status,
            @RequestParam(defaultValue = "false") boolean lowStockOnly,
            @RequestParam(defaultValue = "10") int threshold,
            @PageableDefault(size = 20, sort = "availableQuantity", direction = Sort.Direction.ASC) Pageable pageable
    ) {
        return inventoryService.getAllInventory(search, status, lowStockOnly, threshold, pageable);
    }

    @GetMapping("/summary")
    public InventorySummaryResponseDto getSummary(@RequestParam(defaultValue = "10") int threshold) {
        return inventoryService.getInventorySummary(threshold);
    }

    @GetMapping("/{productId}")
    public InventoryResponseDto getInventory(@PathVariable String productId){
        return inventoryService.getInventory(productId);
    }

    @PostMapping("/{productId}")
    public InventoryResponseDto updateInventory(
            @PathVariable String productId,
            @jakarta.validation.Valid @RequestBody InventoryUpdateRequestDto request
    ){
        return inventoryService.updateInventory(productId, request);
    }
}
