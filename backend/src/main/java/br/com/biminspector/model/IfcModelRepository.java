package br.com.biminspector.model;

import java.util.List;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface IfcModelRepository extends JpaRepository<IfcModel, UUID> {

    Page<IfcModel> findByProjectId(UUID projectId, Pageable pageable);

    @Query("select m.storageKey from IfcModel m where m.projectId = :projectId")
    List<String> findStorageKeysByProjectId(@Param("projectId") UUID projectId);
}
