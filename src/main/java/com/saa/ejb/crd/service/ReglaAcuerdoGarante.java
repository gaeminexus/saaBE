package com.saa.ejb.crd.service;

/**
 * D15 (b) (P3-e1, decision del usuario 2026-11-29): un acuerdo de condonacion puede pagarse con los APORTES DEL GARANTE. El garante puede dejar su saldo en cero para otro prestamo, pero solo
 * hasta el saldo de ESE prestamo (el acuerdo liquida el prestamo: pagado + condonado = adeudado), solo si es garante registrado y activo de ese prestamo (GRPR) y con el DOCUMENTO DE ACEPTACION del
 * garante adjunto, obligatorio. Detras de {@code saa.acuerdo.vigentesYGarante} (APAGADA por defecto, la misma que los acuerdos sobre vigentes): apagada, un {@code idGarante} se RECHAZA (no se usan
 * los aportes del deudor en silencio). El APRT negativo y el pago de aportes salen a nombre del TITULAR de los aportes (el garante); el prestamo recibe el pago.
 */
public final class ReglaAcuerdoGarante {

    private ReglaAcuerdoGarante() {
    }

    /** Error si el pedido del acuerdo trae garante y no se puede atender, o {@code null} si esta bien o no trae garante. */
    public static String errorDeSolicitud(Long idGarante, String rutaDocumentoGarante, double valorPagarAportes, double tolerancia, boolean propiedadEncendida) {
        if (idGarante == null) {
            return null;
        }
        if (!propiedadEncendida) {
            return "GARANTE_NO_HABILITADO: el pago de un acuerdo con aportes del garante no está habilitado (saa.acuerdo.vigentesYGarante apagada); no se usan los aportes del deudor en su lugar.";
        }
        if (valorPagarAportes <= tolerancia) {
            return "idGarante solo aplica con valorPagarAportes > 0: el garante paga con sus aportes.";
        }
        if (rutaDocumentoGarante == null || rutaDocumentoGarante.trim().isEmpty()) {
            return "rutaDocumentoGarante es obligatoria: el pago con aportes del garante exige el documento de aceptación firmado por el garante.";
        }
        return null;
    }

    /** ¿El saldo del garante alcanza SOLO para este prestamo? El aporte consumido no puede pasar de lo que se paga en el acuerdo. */
    public static boolean aportesNoPasanDelPago(double valorPagarAportes, double totalPagar, double tolerancia) {
        return valorPagarAportes <= totalPagar + tolerancia;
    }
}
