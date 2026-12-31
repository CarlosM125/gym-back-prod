package com.example.gymbackend.modules.purchases;

import com.example.gymbackend.model.Branch;
import com.example.gymbackend.model.Customer;
import com.example.gymbackend.model.Membership;
import com.example.gymbackend.model.MembershipPlan;
import com.example.gymbackend.model.Product;
import com.example.gymbackend.payload.dto.MembershipDTO;
import com.example.gymbackend.service.impl.MembershipServiceImpl;
import com.example.gymbackend.modules.finance.dto.ExpenseDTO;
import com.example.gymbackend.modules.finance.service.FinanceService;
import com.example.gymbackend.modules.purchases.dto.PurchaseDTO;
import com.example.gymbackend.modules.purchases.dto.PurchaseItemDTO;
import com.example.gymbackend.modules.purchases.dto.StockAdjustmentDTO;
import com.example.gymbackend.modules.purchases.model.InventoryMovement;
import com.example.gymbackend.modules.purchases.model.Purchase;
import com.example.gymbackend.modules.purchases.model.PurchaseItem;
import com.example.gymbackend.modules.purchases.repository.InventoryMovementRepository;
import com.example.gymbackend.modules.purchases.repository.PurchaseRepository;
import com.example.gymbackend.modules.purchases.repository.SupplierRepository;
import com.example.gymbackend.modules.purchases.service.InventoryKardexService;
import com.example.gymbackend.modules.purchases.service.PurchaseServiceImpl;
import com.example.gymbackend.payload.dto.AccessCheckRequestDTO;
import com.example.gymbackend.payload.dto.AccessCheckResponseDTO;
import com.example.gymbackend.repository.*;
import com.example.gymbackend.service.AuditLogService;
import com.example.gymbackend.service.impl.AccessServiceImpl;
import com.example.gymbackend.util.AppTime;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PurchasesAndExpirationTest {

    @Mock private SupplierRepository supplierRepository;
    @Mock private PurchaseRepository purchaseRepository;
    @Mock private InventoryMovementRepository movementRepository;
    @Mock private ProductRepository productRepository;
    @Mock private BranchRepository branchRepository;
    @Mock private FinanceService financeService;
    @Mock private InventoryKardexService kardexService;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private PurchaseServiceImpl purchaseService;

    @Test
    void membershipDueToday_isExpiredAndRequiresPaymentBeforeTraining() {
        CustomerRepository custRepo = mock(CustomerRepository.class);
        MembershipRepository memRepo = mock(MembershipRepository.class);
        MembershipTransactionRepository txRepo = mock(MembershipTransactionRepository.class);
        BranchRepository brRepo = mock(BranchRepository.class);
        AccessLogRepository logRepo = mock(AccessLogRepository.class);

        AccessServiceImpl accessService = new AccessServiceImpl(custRepo, memRepo, txRepo, brRepo, logRepo);

        LocalDate today = AppTime.today();
        Customer c = new Customer();
        c.setId(1L);
        c.setFullName("Cliente Prueba");
        c.setDocumentId("1712345678");
        c.setStatus("ACTIVE");

        // Paid 1 month ago -> due date (endDate) is TODAY (e.g. paid Jan 8, today is Feb 8)
        Membership memDueToday = new Membership();
        memDueToday.setId(10L);
        memDueToday.setCustomer(c);
        memDueToday.setStartDate(today.minusMonths(1));
        memDueToday.setEndDate(today);
        memDueToday.setStatus("ACTIVE");
        memDueToday.setEntriesUsed(5);

        when(custRepo.findById(1L)).thenReturn(Optional.of(c));
        when(memRepo.findByCustomerId(1L)).thenReturn(List.of(memDueToday));
        when(txRepo.findByCustomerId(1L)).thenReturn(List.of());
        when(logRepo.existsByMembershipIdAndAccessDateAndEntryCountedTrue(10L, today)).thenReturn(false);
        when(logRepo.findFirstByCustomerIdOrderByCheckedAtDesc(1L)).thenReturn(Optional.empty());

        AccessCheckRequestDTO req = new AccessCheckRequestDTO();
        req.setCustomerId(1L);
        req.setSource("PC_KIOSK");

        AccessCheckResponseDTO res = accessService.checkAccess(req);
        assertEquals("EXPIRED", res.getAccessStatus());
        assertEquals(0L, res.getDaysRemaining());
        assertFalse(Boolean.TRUE.equals(res.getEntryCounted()));
        assertTrue(res.getMessage().toLowerCase().contains("vence hoy"));
        assertEquals(5, memDueToday.getEntriesUsed()); // Must NOT deduct an entry when expired today!

        // Day before payment due date (endDate = tomorrow) -> allowed as last training day!
        memDueToday.setEndDate(today.plusDays(1));
        AccessCheckResponseDTO resDayBefore = accessService.checkAccess(req);
        assertEquals("EXPIRING_SOON", resDayBefore.getAccessStatus());
        assertEquals(1L, resDayBefore.getDaysRemaining());
        assertTrue(Boolean.TRUE.equals(resDayBefore.getEntryCounted()));
        assertEquals(6, memDueToday.getEntriesUsed());
    }

    @Test
    void registerPurchase_updatesWeightedAverageCostKardexAndLinkedExpense() {
        Product water = new Product();
        water.setId(5L);
        water.setName("Agua 500ml");
        water.setPrice(1.0);
        water.setCost(0.40);
        water.setTrackStock(true);
        water.setStock(10);

        when(productRepository.findById(5L)).thenReturn(Optional.of(water));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> {
            Purchase p = inv.getArgument(0);
            if (p.getId() == null) p.setId(44L);
            return p;
        });
        when(financeService.registerExpense(any(ExpenseDTO.class), eq("admin")))
                .thenReturn(ExpenseDTO.builder().id(88L).status("PAGADO").build());

        PurchaseDTO created = purchaseService.registerPurchase(PurchaseDTO.builder()
                .supplierName("Distribuidora Tesalia")
                .invoiceNumber("FAC-009")
                .paymentMethod("TRANSFERENCIA")
                .paymentStatus("PAGADA")
                .taxAmount(0.0)
                .items(List.of(PurchaseItemDTO.builder()
                        .productId(5L)
                        .quantity(10)
                        .unitCost(0.60)
                        .build()))
                .build(), "admin");

        assertEquals(44L, created.getId());
        assertEquals(6.0, created.getTotalAmount());
        assertEquals(88L, created.getLinkedExpenseId());
        assertEquals(20, water.getStock());
        assertEquals(0.50, water.getCost()); // (10*0.40 + 10*0.60) / 20 = 0.50

        verify(kardexService).recordMovement(
                eq(water), isNull(), eq("COMPRA"), eq(10), eq(10), eq(20),
                eq(0.60), eq("PURCHASE"), eq(44L), any(LocalDate.class), eq("admin"), contains("FAC-009"));
        verify(financeService).registerExpense(argThat(e ->
                "PAGADO".equals(e.getStatus()) && e.getAmount() == 6.0 && "PURCHASES".equals(e.getCategoryCode())), eq("admin"));
    }

    @Test
    void payCreditAndCancelPurchase_syncsFinanceAndReversesStock() {
        Product protein = new Product();
        protein.setId(9L);
        protein.setName("Proteína Scoop");
        protein.setStock(12);
        protein.setCost(1.50);

        Purchase p = new Purchase();
        p.setId(55L);
        p.setSupplierName("Suplementos EC");
        p.setTotalAmount(15.0);
        p.setPaymentMethod("TRANSFERENCIA");
        p.setPaymentStatus("CREDITO");
        p.setLinkedExpenseId(99L);
        p.setCancelled(false);

        PurchaseItem item = new PurchaseItem();
        item.setPurchase(p);
        item.setProduct(protein);
        item.setProductName(protein.getName());
        item.setQuantity(10);
        item.setUnitCost(1.50);
        item.setLineTotal(15.0);
        p.setItems(List.of(item));

        when(purchaseRepository.findById(55L)).thenReturn(Optional.of(p));
        when(purchaseRepository.save(any(Purchase.class))).thenAnswer(inv -> inv.getArgument(0));

        PurchaseDTO paid = purchaseService.payCreditPurchase(55L, "EFECTIVO", LocalDate.of(2026, 12, 24), "FAC-55", "admin");
        assertEquals("PAGADA", paid.getPaymentStatus());
        verify(financeService).markExpensePaid(99L, "EFECTIVO", LocalDate.of(2026, 12, 24), "FAC-55", "admin");

        PurchaseDTO cancelled = purchaseService.cancelPurchase(55L, "admin");
        assertTrue(Boolean.TRUE.equals(cancelled.getCancelled()));
        assertEquals(2, protein.getStock()); // 12 - 10 = 2
        verify(financeService).cancelExpense(99L, "admin");
        verify(kardexService).recordMovement(
                eq(protein), isNull(), eq("ANULACION_COMPRA"), eq(-10), eq(12), eq(2),
                eq(1.50), eq("PURCHASE"), eq(55L), any(LocalDate.class), eq("admin"), anyString());
    }

    @Test
    void manualStockAdjustment_validatesStockAndLogsKardex() {
        Product bar = new Product();
        bar.setId(3L);
        bar.setName("Barra Proteica");
        bar.setStock(4);
        bar.setCost(1.20);
        bar.setTrackStock(true);

        when(productRepository.findById(3L)).thenReturn(Optional.of(bar));
        when(kardexService.recordMovement(any(), any(), anyString(), anyInt(), anyInt(), anyInt(), any(), anyString(), any(), any(), anyString(), anyString()))
                .thenAnswer(inv -> {
                    InventoryMovement m = new InventoryMovement();
                    m.setId(77L);
                    m.setProduct(bar);
                    m.setProductName(bar.getName());
                    m.setMovementType(inv.getArgument(2));
                    m.setQuantityDelta(inv.getArgument(3));
                    m.setStockBefore(inv.getArgument(4));
                    m.setStockAfter(inv.getArgument(5));
                    return m;
                });

        assertThrows(IllegalArgumentException.class, () -> purchaseService.registerStockAdjustment(
                StockAdjustmentDTO.builder().productId(3L).adjustmentType("SALIDA").quantity(5).build(), "admin"));

        var mov = purchaseService.registerStockAdjustment(
                StockAdjustmentDTO.builder().productId(3L).adjustmentType("ENTRADA").quantity(6).notes("Conteo").build(), "admin");
        assertEquals(10, bar.getStock());
        assertEquals("AJUSTE_ENTRADA", mov.getMovementType());
        assertEquals(4, mov.getStockBefore());
        assertEquals(10, mov.getStockAfter());
    }

    @Test
    void renewActiveMembership_blocksBeforeEndDateAndAllowsOnOrAfterEndDate() {
        MembershipRepository memRepo = mock(MembershipRepository.class);
        CustomerRepository custRepo = mock(CustomerRepository.class);
        BranchRepository brRepo = mock(BranchRepository.class);
        MembershipPlanRepository planRepo = mock(MembershipPlanRepository.class);
        MembershipTransactionRepository txRepo = mock(MembershipTransactionRepository.class);
        AuditLogService auditSvc = mock(AuditLogService.class);

        MembershipServiceImpl membershipService = new MembershipServiceImpl(
                memRepo, custRepo, brRepo, planRepo, txRepo, auditSvc);

        LocalDate today = AppTime.today();
        LocalDate activeEnd = today.plusDays(10);

        Customer customer = new Customer();
        customer.setId(5L);
        customer.setFullName("Juan Activo");
        customer.setDocumentId("1799999999");

        Branch branch = new Branch();
        branch.setId(1L);
        branch.setName("Principal");

        MembershipPlan monthlyPlan = new MembershipPlan();
        monthlyPlan.setId(2L);
        monthlyPlan.setName("Mensual");
        monthlyPlan.setDurationUnit("MONTHS");
        monthlyPlan.setDurationMonths(1);
        monthlyPlan.setPriceAmount(35.0);

        Membership activeMem = new Membership();
        activeMem.setId(100L);
        activeMem.setCustomer(customer);
        activeMem.setBranch(branch);
        activeMem.setPlan(monthlyPlan);
        activeMem.setStartDate(today.minusDays(20));
        activeMem.setEndDate(activeEnd);
        activeMem.setStatus("ACTIVE");

        when(custRepo.findByDocumentId("1799999999")).thenReturn(Optional.of(customer));
        when(brRepo.findById(1L)).thenReturn(Optional.of(branch));
        when(planRepo.findById(2L)).thenReturn(Optional.of(monthlyPlan));
        when(memRepo.findByCustomerId(5L)).thenReturn(List.of(activeMem));
        when(txRepo.findByCustomerId(5L)).thenReturn(List.of());
        when(memRepo.save(any(Membership.class))).thenAnswer(inv -> {
            Membership m = inv.getArgument(0);
            if (m.getId() == null) m.setId(101L);
            return m;
        });

        // 1. Intento de renovar ANTES de que finalice la membresía activa -> BLOQUEADO
        MembershipDTO overlappingReq = MembershipDTO.builder()
                .documentId("1799999999")
                .customerFullName("Juan Activo")
                .branchId(1L)
                .planId(2L)
                .amountPaid(35.0)
                .startDate(today)
                .paymentMethod("EFECTIVO")
                .build();
        IllegalArgumentException ex = assertThrows(IllegalArgumentException.class,
                () -> membershipService.createOrRenewMembership(overlappingReq));
        assertTrue(ex.getMessage().contains(activeEnd.toString()));

        // 2. Renovación anticipada iniciando exactamente el día de finalización (activeEnd) -> PERMITIDA
        MembershipDTO scheduledReq = MembershipDTO.builder()
                .documentId("1799999999")
                .customerFullName("Juan Activo")
                .branchId(1L)
                .planId(2L)
                .amountPaid(35.0)
                .startDate(activeEnd)
                .paymentMethod("EFECTIVO")
                .build();
        MembershipDTO renewed = membershipService.createOrRenewMembership(scheduledReq);
        assertEquals(activeEnd, renewed.getStartDate());
        assertEquals(activeEnd.plusMonths(1), renewed.getEndDate());
        assertEquals("ACTIVE", renewed.getStatus());

        // 3. Plan por cupos agotados (20/20 usados aunque falten días) -> PERMITIDA hoy mismo
        activeMem.setStatus("ACTIVE");
        activeMem.setMaxEntries(20);
        activeMem.setEntriesUsed(20);
        MembershipDTO exhaustedReq = MembershipDTO.builder()
                .documentId("1799999999")
                .customerFullName("Juan Activo")
                .branchId(1L)
                .planId(2L)
                .amountPaid(35.0)
                .startDate(today)
                .paymentMethod("EFECTIVO")
                .build();
        MembershipDTO renewedExhausted = membershipService.createOrRenewMembership(exhaustedReq);
        assertEquals(today, renewedExhausted.getStartDate());
    }
}
