package com.example.gymbackend.util;

import com.example.gymbackend.model.Product;
import com.example.gymbackend.model.ProductSale;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Clasificador centralizado de Pases Diarios (entradas por un día sin ficha de cliente).
 * Permite separar ingresos y conteo de Pases Diarios respecto de Productos (bebidas/suplementos)
 * en Caja, Correo de Cierre, Estado de Resultados (P&L), CSV SRI y Data Warehouse.
 */
public final class DailyPassUtil {

    public static final String CATEGORY_DAILY_PASS = "Pases Diarios";

    private DailyPassUtil() {
    }

    public static boolean isDailyPassCategory(String category) {
        if (category == null || category.isBlank()) {
            return false;
        }
        String normalized = Normalizer.normalize(category.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\s+", " ");
        return normalized.equals("pases diarios")
                || normalized.equals("pase diario")
                || normalized.equals("diarios")
                || normalized.equals("diario")
                || normalized.equals("entradas diarias")
                || normalized.equals("entrada diaria");
    }

    public static boolean isDailyPassProduct(Product product) {
        return product != null && isDailyPassCategory(product.getCategory());
    }

    public static boolean isDailyPassSale(ProductSale sale) {
        if (sale == null) {
            return false;
        }
        if (isDailyPassCategory(sale.getCategory())) {
            return true;
        }
        return sale.getProduct() != null && isDailyPassCategory(sale.getProduct().getCategory());
    }
}
