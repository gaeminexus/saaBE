package com.saa.ejb.crd.service.dto;

/**
 * E-C: lo que el paso ⑮ reversa de la provisión por UN pago posterior al corte: la cuota, el pago (el primero de la cuota) al que se liga el MVIC 2, y el interés y la mora que
 * se reversan (siempre {@code min(pagado después del corte − ya reversado, provisionado)}).
 */
public class ReversoPagoPosterior implements java.io.Serializable {

    private static final long serialVersionUID = 1L;

    private final Long idCuota;
    private final Long idPrestamo;
    private final Long idPago;
    private final Long idTipoPrestamo;
    private final double interes;
    private final double mora;

    public ReversoPagoPosterior(Long idCuota, Long idPrestamo, Long idPago, Long idTipoPrestamo, double interes, double mora) {
        this.idCuota = idCuota;
        this.idPrestamo = idPrestamo;
        this.idPago = idPago;
        this.idTipoPrestamo = idTipoPrestamo;
        this.interes = interes;
        this.mora = mora;
    }

    public Long getIdCuota() { return idCuota; }
    public Long getIdPrestamo() { return idPrestamo; }
    public Long getIdPago() { return idPago; }
    public Long getIdTipoPrestamo() { return idTipoPrestamo; }
    public double getInteres() { return interes; }
    public double getMora() { return mora; }
}
