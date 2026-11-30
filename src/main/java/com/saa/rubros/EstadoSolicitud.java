/**
 * Copyright � Gaemi Soft C�a. Ltda. , 2011 Reservados todos los derechos  
 * Jos� Lucuma E6-95 y Pedro Cornelio
 * Quito - Ecuador
 * Este programa est� protegido por las leyes de derechos de autor y otros tratados internacionales.
 * La reproducci�n o la distribuci�n no autorizadas de este programa, o de cualquier parte del mismo, 
 * est� penada por la ley y con severas sanciones civiles y penales, y ser� objeto de todas las
 * acciones judiciales que correspondan.
 * Usted no puede divulgar dicha Informaci�n confidencial y se utilizar� s�lo en  conformidad  
 * con los t�rminos del acuerdo de licencia que ha introducido dentro de Gaemi Soft.
**/
package com.saa.rubros;

/**
 * @author GaemiSoft
 *         Estados de la solicitud de préstamo (CRD.SLPR, SLPRESTD). Constantes planas: no se leen del catálogo de rubros (DISENO-MODULO-SOLICITUDES.md §3.5)
 */
public interface EstadoSolicitud {

	// Ids de los elementos hijos
	public static final int RAIZ = 0;
	public static final int INGRESADA = 1;
	public static final int EN_APROBACION = 2;
	public static final int DEVUELTA = 3;
	public static final int APROBADA = 4;
	public static final int RECHAZADA = 5;
	public static final int DESISTIDA = 6;
	
}
