package com.saa.ejb.crd.dao;

import java.util.List;

import com.saa.basico.util.EntityDao;
import com.saa.model.crd.Desembolso;

import jakarta.ejb.Local;

@Local
public interface DesembolsoDaoService extends EntityDao<Desembolso> {
    /** Mayor correlativo del año para la empresa (0 si no hay). */
    Long selectMaxCorrelativo(Long idEmpresa, Long anio) throws Throwable;

    /** Desembolsos de la empresa filtrados por estado y por fecha de creación (todos los filtros son opcionales), el más reciente primero. */
    List<Desembolso> selectFiltrados(Long idEmpresa, Long estado, java.time.LocalDateTime desde, java.time.LocalDateTime hasta) throws Throwable;

}
