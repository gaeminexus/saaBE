package com.saa.ejb.rhh.service;

import com.saa.ejb.rhh.service.dto.SugerenciasCuentaLiquidacionExterna;

import jakarta.ejb.Local;
import jakarta.ejb.TransactionAttribute;
import jakarta.ejb.TransactionAttributeType;

/**
 * P3-e2 H05 (2): sugiere la cuenta contable de cada concepto de la liquidacion de ex trabajadores, resuelta por la PLANTILLA de liquidacion de la
 * configuracion de nomina de la empresa. Nunca devuelve un numero de cuenta escrito en el codigo.
 */
@Local
public interface CuentaSugeridaLiquidacionExternaService {

	/**
	 * @param idEmpresa		: Id de la empresa
	 * @return				: Las sugerencias que la plantilla resuelve, y avisos de lo que no (sin plantilla, sin la linea, linea con la cuenta marcadora).
	 * 						  Nunca lanza por «no configurado»: devuelve vacio y un aviso.
	 * @throws Throwable	: Solo ante un fallo inesperado
	 */
	@TransactionAttribute(TransactionAttributeType.SUPPORTS)
	SugerenciasCuentaLiquidacionExterna sugerir(Long idEmpresa) throws Throwable;
}
