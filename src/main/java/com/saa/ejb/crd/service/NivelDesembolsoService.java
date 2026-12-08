package com.saa.ejb.crd.service;

import java.util.List;

import com.saa.basico.util.DatosBusqueda;
import com.saa.basico.util.EntityService;
import com.saa.model.crd.NivelDesembolso;

import jakarta.ejb.Local;

@Local
public interface NivelDesembolsoService extends EntityService<NivelDesembolso> {
    NivelDesembolso selectById(Long id) throws Throwable;
    List<NivelDesembolso> selectAll() throws Throwable;
    List<NivelDesembolso> selectByCriteria(List<DatosBusqueda> datos) throws Throwable;

    /** Agrega (código nulo) o cambia un nivel con sus validaciones; {@code usuario} tiene que existir. IncomeException con el motivo. */
    NivelDesembolso guardar(NivelDesembolso registro, String usuario) throws Throwable;

    /** Lo deja inactivo ({@code ESTD = 0}); no se borra (hay autorizaciones que lo referencian). */
    NivelDesembolso inactivar(Long id, String usuario) throws Throwable;

    /** Niveles de la empresa (activos e inactivos), por orden. */
    List<NivelDesembolso> selectByEmpresa(Long idEmpresa) throws Throwable;
}
