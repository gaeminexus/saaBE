package com.saa.ejb.rhh.service;

import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna;

import jakarta.ejb.Local;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * P3-e2 H05 (2) y (3): sugiere la cuenta contable de cada concepto de la liquidacion de ex trabajadores, resuelta por la PLANTILLA de liquidacion de la
 * configuracion de nomina de la empresa. Nunca devuelve un numero de cuenta escrito en el codigo.
 */
@Local
public interface CuentaSugeridaLiquidacionExternaService {

	/** Igual que {@link #sugerir(Long, java.time.LocalDate)} sin fecha de salida: solo la parte anterior al corte (linea 46). */
	@TransactionAttribute(TransactionAttributeType.SUPPORTS)
	SugerenciasCuentaLiquidacionExterna sugerir(Long idEmpresa) throws Throwable;

	/**
	 * @param idEmpresa		: Id de la empresa
	 * @param fechaSalida	: Fecha de salida de la liquidacion; con ella desde el corte del SAA (saa.rhh.fechaArranqueSaa) cada concepto del 2 al 6
	 * 						  sugiere ademas su linea de provision del SAA. Nula: se trata como anterior al corte.
	 * @return				: Las sugerencias que la plantilla resuelve, y avisos de lo que no (sin plantilla, sin la linea, linea con la cuenta marcadora).
	 * 						  Nunca lanza por «no configurado»: devuelve vacio y un aviso.
	 * @throws Throwable	: Solo ante un fallo inesperado
	 */
	@TransactionAttribute(TransactionAttributeType.SUPPORTS)
	SugerenciasCuentaLiquidacionExterna sugerir(Long idEmpresa, java.time.LocalDate fechaSalida) throws Throwable;
}
