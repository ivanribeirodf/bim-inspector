package br.com.biminspector.analysis;

import java.time.Instant;
import java.util.Collection;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ValidationRunRepository extends JpaRepository<ValidationRun, UUID> {

    Page<ValidationRun> findByModelId(UUID modelId, Pageable pageable);

    Optional<ValidationRun> findFirstByModelIdAndStatusIn(UUID modelId, Collection<ValidationRunStatus> statuses);

    /** Marca como falhas as execuções que ficaram abertas (por exemplo, quando o backend reiniciou). */
    @Modifying
    @Query("""
            update ValidationRun r
               set r.status = br.com.biminspector.analysis.ValidationRunStatus.FAILED,
                   r.finishedAt = :now,
                   r.errorCode = :code,
                   r.errorMessage = :message,
                   r.version = r.version + 1
             where r.status in (br.com.biminspector.analysis.ValidationRunStatus.PENDING,
                                br.com.biminspector.analysis.ValidationRunStatus.RUNNING)
            """)
    int failOpenRuns(@Param("now") Instant now, @Param("code") String code, @Param("message") String message);
}
