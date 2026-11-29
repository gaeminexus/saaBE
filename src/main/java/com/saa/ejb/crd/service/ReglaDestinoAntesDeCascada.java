package com.saa.ejb.crd.service;

import com.saa.rubros.DestinoSobrante;

/**
 * P5 parte 2 (pedido del líder, 2026-11-29): el destino del sobrante elegido por el operador (CRD.DSSB) actúa ANTES de la
 * cascada del motor, no solo sobre lo que el motor no logra colocar.
 * <ul>
 * <li>Con un destino activo de tipo 3 (devolución) o 2 (aporte), al motor va solo lo exigible al corte de la carga (saldo de las
 * cuotas que vencen hasta el último día del mes de afectación); lo que sobre pasa por {@code aplicarDestinoSobrante}.</li>
 * <li>En aportes (AH) con esos destinos el devengo no anticipa meses posteriores al de la carga: el exceso va al destino.</li>
 * <li>Destino «aporte» con la propiedad encendida: una sola fila APRT EXCEDENTE_PETRO sin devengo y con la marca del producto.</li>
 * <li>Al registrar un destino «aporte» se valida que el partícipe tenga ese tipo (vigencia o aportes previos).</li>
 * <li>Un destino que no aplica nada es una novedad bloqueante explícita, nunca silencio.</li>
 * </ul>
 * Con la propiedad apagada (por defecto), o con destino 1 (siguiente cuota) o sin destino, todo queda exactamente como antes.
 */
public final class ReglaDestinoAntesDeCascada {

    public static final String PROPIEDAD = "saa.petro.destinoAntesDeCascada";

    private ReglaDestinoAntesDeCascada() {
    }

    public static boolean activa() {
        return Boolean.parseBoolean(System.getProperty(PROPIEDAD, "false").trim());
    }

    /** ¿El tipo de destino se ejecuta antes de la cascada? Solo devolución (3) y aporte (2); la siguiente cuota (1) no. */
    public static boolean actuaAntesDeLaCascada(int tipoDestino) {
        return tipoDestino == DestinoSobrante.DEVOLUCION || tipoDestino == DestinoSobrante.APORTE;
    }

    /** Lo que sobra sobre lo exigible, a centavos; 0 si lo recibido no pasa de lo exigible (o no hay dato). */
    public static double sobranteSobreExigible(double recibido, double exigible) {
        double sobra = Math.round((recibido - Math.max(0.0, exigible)) * 100.0) / 100.0;
        return sobra > 0.01 ? sobra : 0.0;
    }

    /** ¿Una cuota cuenta como exigible al corte? Vence en o antes del corte (sin fecha de vencimiento: no cuenta). */
    public static boolean exigibleAlCorte(java.time.LocalDateTime vencimiento, java.time.LocalDateTime corte) {
        return vencimiento != null && corte != null && !vencimiento.isAfter(corte);
    }

    /** ¿El partícipe tiene el tipo de aporte? Con una vigencia de ese tipo, o con aportes previos de ese tipo. */
    public static boolean tieneTipoAporte(boolean conVigenciaDelTipo, double aportadoDelTipo) {
        return conVigenciaDelTipo || aportadoDelTipo > 0.005;
    }

    /** Mensaje de la novedad bloqueante cuando el destino elegido no aplicó (todo o parte) de lo que le tocaba. */
    public static String mensajeSinEfecto(int tipoDestino, double debia, double aplicado, String contexto) {
        double faltan = Math.round((debia - aplicado) * 100.0) / 100.0;
        return "Destino elegido sin efecto: el destino del sobrante («" + nombreDestino(tipoDestino) + "») debía recibir $"
            + String.format(java.util.Locale.ROOT, "%.2f", debia) + " (" + contexto + ") y aplicó $"
            + String.format(java.util.Locale.ROOT, "%.2f", aplicado) + "; faltan $" + String.format(java.util.Locale.ROOT, "%.2f", faltan)
            + ". Requiere distribución manual (AVPC).";
    }

    public static String nombreDestino(int tipoDestino) {
        switch (tipoDestino) {
        case DestinoSobrante.SIGUIENTE_CUOTA:
            return "siguiente cuota";
        case DestinoSobrante.APORTE:
            return "aporte";
        case DestinoSobrante.DEVOLUCION:
            return "devolución";
        default:
            return "tipo " + tipoDestino;
        }
    }
}
