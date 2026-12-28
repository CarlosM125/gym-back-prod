package com.example.gymbackend.modules.finance.service;

import com.example.gymbackend.modules.finance.model.ExpenseCategory;
import com.example.gymbackend.modules.finance.repository.ExpenseCategoryRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

@Slf4j
@Component
@Order(20)
@RequiredArgsConstructor
public class FinanceCategoryInitializer implements CommandLineRunner {

    private final ExpenseCategoryRepository categoryRepository;

    @Override
    public void run(String... args) {
        List<String[]> defaults = List.of(
                new String[]{"RENT", "Arriendo / Renta", "FIXED", "Arriendo mensual del local o sucursal"},
                new String[]{"UTILITIES", "Servicios Básicos", "FIXED", "Luz eléctrica, agua potable, internet y telefonía"},
                new String[]{"CONSUMABLES", "Consumos e Insumos", "CONSUMPTION", "Botellones de agua, papel, suministros internos del gimnasio"},
                new String[]{"CLEANING", "Limpieza y Desinfección", "OPERATING", "Productos de aseo, desinfectantes y limpieza"},
                new String[]{"MAINTENANCE", "Mantenimiento de Equipos", "OPERATING", "Repuestos, lubricantes, reparación de máquinas y local"},
                new String[]{"MARKETING", "Publicidad y Marketing", "OPERATING", "Pauta en redes, volantes, promociones"},
                new String[]{"TAXES", "Impuestos y Permisos", "FIXED", "SRI, patente municipal, permisos de funcionamiento"},
                new String[]{"PURCHASES", "Compra de Mercadería", "PURCHASE", "Compras de productos para venta e inventario del gimnasio"},
                new String[]{"PAYROLL", "Nómina y Pagos de Personal", "PAYROLL", "Sueldos, quincenas, entrenadores, comisiones y adelantos de personal"},
                new String[]{"HONORARIOS", "Servicios Profesionales / Honorarios", "PAYROLL", "Facturas de instructores externos, nutricionistas y prestadores sin relación de dependencia"},
                new String[]{"OTHER", "Otros Gastos Operativos", "OPERATING", "Gastos varios no clasificados"}
        );

        int created = 0;
        for (String[] row : defaults) {
            if (categoryRepository.findByCodeIgnoreCase(row[0]).isEmpty()) {
                ExpenseCategory cat = new ExpenseCategory();
                cat.setCode(row[0]);
                cat.setName(row[1]);
                cat.setExpenseGroup(row[2]);
                cat.setDescription(row[3]);
                cat.setIsActive(true);
                categoryRepository.save(cat);
                created++;
            }
        }
        if (created > 0) {
            log.info("Finance module initialized {} default expense categories.", created);
        }
    }
}
