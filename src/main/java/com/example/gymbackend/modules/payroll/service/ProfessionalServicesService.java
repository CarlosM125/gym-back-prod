package com.example.gymbackend.modules.payroll.service;

import com.example.gymbackend.modules.payroll.dto.ProfessionalInvoiceDTO;
import com.example.gymbackend.modules.payroll.dto.ProfessionalProviderDTO;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public interface ProfessionalServicesService {

    // Prestadores de servicios profesionales (Sec. 6.15 PRO-01, PRO-02, PRO-12, PRO-13)
    List<ProfessionalProviderDTO> getProviders(boolean includeInactive);
    ProfessionalProviderDTO createProvider(ProfessionalProviderDTO dto);
    ProfessionalProviderDTO updateProvider(Long id, ProfessionalProviderDTO dto);

    // Facturas de honorarios, retenciones SRI y conformidad (PRO-05 a PRO-10 y Sec. 7.4)
    List<ProfessionalInvoiceDTO> getInvoices(LocalDate fromDate, LocalDate toDate, Long providerId);
    ProfessionalInvoiceDTO previewInvoice(ProfessionalInvoiceDTO dto);
    ProfessionalInvoiceDTO registerInvoice(ProfessionalInvoiceDTO dto, String recordedBy);
    ProfessionalInvoiceDTO approveConformity(Long invoiceId, String approvedBy);
    ProfessionalInvoiceDTO markRetentionIssued(Long invoiceId, String retentionNumber, LocalDate issuedDate, String performedBy);
    ProfessionalInvoiceDTO payInvoice(Long invoiceId, String paymentMethod, LocalDate paymentDate, String performedBy);
    ProfessionalInvoiceDTO cancelInvoice(Long invoiceId, String performedBy);

    // Calendario de obligaciones legales y alertas de cumplimiento (Sec. 12 y 8.4)
    List<Map<String, Object>> getComplianceAlerts(LocalDate asOfDate);
}
