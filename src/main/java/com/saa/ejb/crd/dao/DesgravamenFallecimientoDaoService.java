package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.DesgravamenFallecimiento;

import jakarta.ejb.Local;

@Local
public interface DesgravamenFallecimientoDaoService extends EntityDao<DesgravamenFallecimiento> {

    /** Los registros de un partícipe, del más nuevo al más viejo. */
    List<DesgravamenFallecimiento> selectByEntidad(Long idEntidad) throws Throwable;

    /** El desgravamen VIGENTE (registrado o aprobado) de un préstamo, o {@code null}. */
    DesgravamenFallecimiento selectVigenteByPrestamo(Long idPrestamo) throws Throwable;

    /** Lee el registro con bloqueo de escritura (FOR UPDATE): dos aprobaciones simultáneas se serializan. */
    DesgravamenFallecimiento selectParaActualizar(Long idRegistro) throws Throwable;
}
