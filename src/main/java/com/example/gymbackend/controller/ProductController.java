package com.example.gymbackend.controller;

import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Customer;
import com.example.gymbackend.model.Product;
import com.example.gymbackend.model.ProductSale;
import com.example.gymbackend.modules.purchases.service.InventoryKardexService;
import com.example.gymbackend.payload.dto.ProductDTO;
import com.example.gymbackend.payload.dto.ProductSaleDTO;
import com.example.gymbackend.payload.response.ApiResponse;
import com.example.gymbackend.repository.BranchRepository;
import com.example.gymbackend.repository.CustomerRepository;
import com.example.gymbackend.repository.ProductRepository;
import com.example.gymbackend.repository.ProductSaleRepository;
import com.example.gymbackend.util.AppTime;
import com.example.gymbackend.util.DailyPassUtil;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/products")
@RequiredArgsConstructor
public class ProductController {

    private final ProductRepository productRepository;
    private final ProductSaleRepository productSaleRepository;
    private final BranchRepository branchRepository;
    private final CustomerRepository customerRepository;
    private final InventoryKardexService kardexService;

    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<ProductDTO>>> getAllProducts() {
        List<ProductDTO> list = productRepository.findAllByOrderByNameAsc().stream()
                .map(this::toProductDTO)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(list, "Products loaded"));
    }

    @PostMapping
    @Transactional
    public ResponseEntity<ApiResponse<ProductDTO>> createProduct(@RequestBody ProductDTO dto) {
        if (dto.getName() == null || dto.getName().isBlank()) {
            return ResponseEntity.badRequest().body(ApiResponse.error("El nombre del producto es obligatorio"));
        }
        if (dto.getPrice() == null || dto.getPrice() < 0) {
            return ResponseEntity.badRequest().body(ApiResponse.error("El precio debe ser válido"));
        }

        String category = dto.getCategory() != null && !dto.getCategory().isBlank() ? dto.getCategory().trim() : "Bebidas";
        boolean isDailyPass = DailyPassUtil.isDailyPassCategory(category);
        Product p = new Product();
        p.setName(dto.getName().trim());
        p.setCategory(category);
        p.setPrice(dto.getPrice());
        p.setCost(dto.getCost());
        p.setTrackStock(!isDailyPass && Boolean.TRUE.equals(dto.getTrackStock()));
        p.setStock(isDailyPass ? 0 : (dto.getStock() != null ? dto.getStock() : 0));
        p.setIsActive(dto.getIsActive() != null ? dto.getIsActive() : true);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(toProductDTO(productRepository.save(p)), "Producto creado"));
    }

    @PutMapping("/{id}")
    @Transactional
    public ResponseEntity<ApiResponse<ProductDTO>> updateProduct(@PathVariable Long id, @RequestBody ProductDTO dto) {
        Product p = productRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado"));

        if (dto.getName() != null && !dto.getName().isBlank()) p.setName(dto.getName().trim());
        if (dto.getCategory() != null && !dto.getCategory().isBlank()) p.setCategory(dto.getCategory().trim());
        if (dto.getPrice() != null && dto.getPrice() >= 0) p.setPrice(dto.getPrice());
        if (dto.getCost() != null) p.setCost(dto.getCost());
        if (dto.getTrackStock() != null) p.setTrackStock(dto.getTrackStock());
        if (dto.getStock() != null) p.setStock(dto.getStock());
        if (DailyPassUtil.isDailyPassCategory(p.getCategory())) {
            p.setTrackStock(false);
            p.setStock(0);
        }
        if (dto.getIsActive() != null) p.setIsActive(dto.getIsActive());

        return ResponseEntity.ok(ApiResponse.success(toProductDTO(productRepository.save(p)), "Producto actualizado"));
    }

    @PostMapping("/sales")
    @Transactional
    public ResponseEntity<ApiResponse<ProductSaleDTO>> registerSale(
            @RequestBody ProductSaleDTO dto,
            Authentication authentication) {
        if (dto.getProductId() == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Selecciona un producto"));
        }
        int qty = (dto.getQuantity() != null && dto.getQuantity() > 0) ? dto.getQuantity() : 1;

        Product product = productRepository.findById(dto.getProductId())
                .orElseThrow(() -> new IllegalArgumentException("Producto no encontrado"));

        if (Boolean.FALSE.equals(product.getIsActive())) {
            return ResponseEntity.badRequest().body(ApiResponse.error("Este producto está desactivado"));
        }

        int stockBefore = product.getStock() != null ? product.getStock() : 0;
        int stockAfter = stockBefore;
        if (Boolean.TRUE.equals(product.getTrackStock())) {
            if (stockBefore < qty) {
                return ResponseEntity.badRequest().body(ApiResponse.error(
                        "Stock insuficiente de " + product.getName() + " (disponible: " + stockBefore + ")"));
            }
            stockAfter = stockBefore - qty;
            product.setStock(stockAfter);
            productRepository.save(product);
        }

        LocalDate today = AppTime.today();
        LocalDate saleDate = dto.getSaleDate() != null ? dto.getSaleDate() : today;
        LocalDateTime saleDateTime = saleDate.equals(today) ? AppTime.now() : saleDate.atTime(12, 0);

        double unitPrice = (dto.getUnitPrice() != null && dto.getUnitPrice() >= 0)
                ? dto.getUnitPrice()
                : product.getPrice();
        double totalAmount = Math.round(unitPrice * qty * 100.0) / 100.0;

        String paymentMethod = (dto.getPaymentMethod() != null && !dto.getPaymentMethod().isBlank())
                ? dto.getPaymentMethod().trim().toUpperCase()
                : "EFECTIVO";

        Branch branch = null;
        if (dto.getBranchId() != null) {
            branch = branchRepository.findById(dto.getBranchId()).orElse(null);
        }
        Customer customer = null;
        if (dto.getCustomerId() != null) {
            customer = customerRepository.findById(dto.getCustomerId()).orElse(null);
        }

        ProductSale sale = new ProductSale();
        sale.setProduct(product);
        sale.setProductName(product.getName());
        sale.setCategory(product.getCategory());
        sale.setQuantity(qty);
        sale.setUnitPrice(unitPrice);
        sale.setTotalAmount(totalAmount);
        sale.setPaymentMethod(paymentMethod);
        sale.setBranch(branch);
        sale.setCustomer(customer);
        sale.setSoldBy(authentication != null ? authentication.getName() : "sistema");
        sale.setNotes(dto.getNotes() != null && !dto.getNotes().isBlank() ? dto.getNotes().trim() : null);
        sale.setSaleDate(saleDate);
        sale.setSaleDateTime(saleDateTime);
        sale.setCancelled(false);

        ProductSale saved = productSaleRepository.save(sale);
        if (Boolean.TRUE.equals(product.getTrackStock())) {
            kardexService.recordMovement(
                    product, branch, "VENTA", -qty, stockBefore, stockAfter,
                    product.getCost(), "SALE", saved.getId(), saleDate, saved.getSoldBy(), saved.getNotes());
        }
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(toSaleDTO(saved), "Venta registrada"));
    }

    @GetMapping("/sales")
    @Transactional(readOnly = true)
    public ResponseEntity<ApiResponse<List<ProductSaleDTO>>> getSales(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(required = false) Long branchId) {
        LocalDate start = fromDate != null ? fromDate : AppTime.today();
        LocalDate end = toDate != null ? toDate : start;
        List<ProductSaleDTO> list = productSaleRepository.findByDateRangeAndBranch(start, end, branchId).stream()
                .map(this::toSaleDTO)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(list, "Sales loaded"));
    }

    @PutMapping("/sales/{id}/cancel")
    @Transactional
    public ResponseEntity<ApiResponse<ProductSaleDTO>> cancelSale(@PathVariable Long id) {
        ProductSale sale = productSaleRepository.findById(id)
                .orElseThrow(() -> new IllegalArgumentException("Venta no encontrada"));
        if (Boolean.TRUE.equals(sale.getCancelled())) {
            return ResponseEntity.ok(ApiResponse.success(toSaleDTO(sale), "La venta ya estaba anulada"));
        }

        sale.setCancelled(true);
        // Restore stock if product tracks stock
        if (sale.getProduct() != null && Boolean.TRUE.equals(sale.getProduct().getTrackStock())) {
            Product product = sale.getProduct();
            int stockBefore = product.getStock() != null ? product.getStock() : 0;
            int stockAfter = stockBefore + sale.getQuantity();
            product.setStock(stockAfter);
            productRepository.save(product);
            kardexService.recordMovement(
                    product, sale.getBranch(), "ANULACION_VENTA", sale.getQuantity(), stockBefore, stockAfter,
                    product.getCost(), "SALE", sale.getId(), AppTime.today(), sale.getSoldBy(),
                    "Anulación de venta #" + sale.getId());
        }

        return ResponseEntity.ok(ApiResponse.success(toSaleDTO(productSaleRepository.save(sale)), "Venta anulada"));
    }

    private ProductDTO toProductDTO(Product p) {
        return ProductDTO.builder()
                .id(p.getId())
                .name(p.getName())
                .category(p.getCategory() != null ? p.getCategory() : "Bebidas")
                .price(p.getPrice())
                .cost(p.getCost())
                .trackStock(Boolean.TRUE.equals(p.getTrackStock()))
                .stock(p.getStock() != null ? p.getStock() : 0)
                .isActive(p.getIsActive() == null || p.getIsActive())
                .build();
    }

    private ProductSaleDTO toSaleDTO(ProductSale s) {
        return ProductSaleDTO.builder()
                .id(s.getId())
                .productId(s.getProduct() != null ? s.getProduct().getId() : null)
                .productName(s.getProductName())
                .category(s.getCategory())
                .quantity(s.getQuantity())
                .unitPrice(s.getUnitPrice())
                .totalAmount(s.getTotalAmount())
                .paymentMethod(s.getPaymentMethod() != null ? s.getPaymentMethod() : "EFECTIVO")
                .branchId(s.getBranch() != null ? s.getBranch().getId() : null)
                .branchName(s.getBranch() != null ? s.getBranch().getName() : null)
                .customerId(s.getCustomer() != null ? s.getCustomer().getId() : null)
                .customerName(s.getCustomer() != null ? s.getCustomer().getFullName() : null)
                .soldBy(s.getSoldBy())
                .notes(s.getNotes())
                .saleDate(s.getSaleDate())
                .saleDateTime(s.getSaleDateTime())
                .cancelled(Boolean.TRUE.equals(s.getCancelled()))
                .build();
    }
}
