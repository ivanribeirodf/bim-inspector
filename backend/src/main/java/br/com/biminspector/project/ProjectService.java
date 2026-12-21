package br.com.biminspector.project;

import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import br.com.biminspector.model.IfcModelService;

@Service
@Transactional(readOnly = true)
public class ProjectService {

    private final ProjectRepository repository;
    private final IfcModelService models;

    public ProjectService(ProjectRepository repository, IfcModelService models) {
        this.repository = repository;
        this.models = models;
    }

    public Page<ProjectResponse> list(String search, Pageable pageable) {
        Page<Project> page = StringUtils.hasText(search)
                ? repository.search(search.strip(), pageable)
                : repository.findAll(pageable);
        return page.map(ProjectResponse::from);
    }

    public ProjectResponse get(UUID id) {
        return ProjectResponse.from(find(id));
    }

    @Transactional
    public ProjectResponse create(ProjectRequest request) {
        ProjectRequest data = request.normalized();
        if (data.code() != null && repository.existsByCodeIgnoreCase(data.code())) {
            throw new DuplicateProjectCodeException(data.code());
        }
        Project project = new Project(data.name(), data.code(), data.description());
        return ProjectResponse.from(saveChecked(project, data.code()));
    }

    @Transactional
    public ProjectResponse update(UUID id, ProjectRequest request) {
        ProjectRequest data = request.normalized();
        Project project = find(id);
        if (data.code() != null && repository.existsByCodeIgnoreCaseAndIdNot(data.code(), id)) {
            throw new DuplicateProjectCodeException(data.code());
        }
        project.update(data.name(), data.code(), data.description());
        return ProjectResponse.from(saveChecked(project, data.code()));
    }

    @Transactional
    public void delete(UUID id) {
        Project project = find(id);
        models.deleteFilesAfterCommit(id);
        repository.delete(project);
    }

    private Project find(UUID id) {
        return repository.findById(id).orElseThrow(() -> new ProjectNotFoundException(id));
    }

    /** O índice único no banco cobre a corrida entre duas gravações com o mesmo código. */
    private Project saveChecked(Project project, String code) {
        try {
            return repository.saveAndFlush(project);
        } catch (DataIntegrityViolationException e) {
            throw new DuplicateProjectCodeException(code);
        }
    }
}
