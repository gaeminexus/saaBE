package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.DesembolsoPrestamo;

import jakarta.ejb.Local;

@Local
public interface DesembolsoPrestamoDaoService extends EntityDao<DesembolsoPrestamo> {
    /** Filas del desembolso, por orden. */
    List<DesembolsoPrestamo> selectByDesembolso(Long idDesembolso) throws Throwable;

    /** Historia de un préstamo en desembolsos (todas las filas, la más reciente primero). */
    List<DesembolsoPrestamo> selectByPrestamo(Long idPrestamo) throws Throwable;

    /** Fila vigente del préstamo en un desembolso NO anulado, o null. Es la condición 5 de la regla «por desembolsar». */
    DesembolsoPrestamo selectVigenteEnDesembolsoActivo(Long idPrestamo) throws Throwable;

    /** Fila que tiene esa orden de Tesorería (la más reciente), o null. */
    DesembolsoPrestamo selectByOrden(Long idOrden) throws Throwable;

}
