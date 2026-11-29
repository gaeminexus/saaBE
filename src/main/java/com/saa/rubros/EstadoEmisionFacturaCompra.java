package com.saa.rubros;

/**
 * Estado de emision de los documentos de compra (columna {@code estadoEmision}: FCTC, NTDC, NTCC, liquidaciones). Del lado compra no hay otro
 * catalogo: este reune el literal 3 que antes estaba suelto en varias consultas. No confundir con {@link CriterioVentaVigente}, que es del lado venta.
 */
public interface EstadoEmisionFacturaCompra {

	/** El documento esta anulado en la emision (el SRI lo da de baja): no cuenta en la cartera ni se puede aplicar contra el. */
	public static final long ANULADA = 3L;

}
