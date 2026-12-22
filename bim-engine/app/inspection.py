"""Extração de metadados de um modelo IFC aberto com o IfcOpenShell.

Funções puras sobre o arquivo já aberto: não leem rede nem armazenamento. Rodam dentro do
processo isolado de ``app.worker``.
"""

from collections import Counter
from typing import Any

import ifcopenshell


def _text(value: Any) -> str | None:
    if value is None:
        return None
    text = str(value).strip()
    return text or None


def _texts(values: Any) -> list[str]:
    if values is None:
        return []
    if isinstance(values, str):
        values = (values,)
    return [text for text in (_text(value) for value in values) if text]


def _header(model: ifcopenshell.file) -> dict[str, Any]:
    file_name = model.header.file_name
    file_description = model.header.file_description
    return {
        "name": _text(file_name.name),
        "time_stamp": _text(file_name.time_stamp),
        "authors": _texts(file_name.author),
        "organizations": _texts(file_name.organization),
        "preprocessor_version": _text(file_name.preprocessor_version),
        "originating_system": _text(file_name.originating_system),
        "authorization": _text(file_name.authorization),
        "description": _texts(file_description.description),
    }


def _applications(model: ifcopenshell.file) -> list[dict[str, Any]]:
    applications = []
    seen = set()
    for application in model.by_type("IfcApplication"):
        developer = application.ApplicationDeveloper
        item = {
            "name": _text(application.ApplicationFullName),
            "version": _text(application.Version),
            "identifier": _text(application.ApplicationIdentifier),
            "developer": _text(getattr(developer, "Name", None)),
        }
        key = tuple(item.values())
        if key not in seen:
            seen.add(key)
            applications.append(item)
    return applications


def _person_name(person: Any) -> str | None:
    if person is None:
        return None
    parts = _texts([person.GivenName, person.FamilyName])
    if parts:
        return " ".join(parts)
    return _text(person.Identification)


def _authors(model: ifcopenshell.file) -> list[dict[str, Any]]:
    """Usuários donos dos objetos (IfcOwnerHistory.OwningUser), sem repetição."""
    authors = []
    seen = set()
    for history in model.by_type("IfcOwnerHistory"):
        owner = history.OwningUser
        if owner is None:
            continue
        item = {
            "person": _person_name(owner.ThePerson),
            "organization": _text(getattr(owner.TheOrganization, "Name", None)),
        }
        key = (item["person"], item["organization"])
        if key not in seen and any(key):
            seen.add(key)
            authors.append(item)
    return authors


def _project(model: ifcopenshell.file) -> dict[str, Any] | None:
    projects = model.by_type("IfcProject")
    if not projects:
        return None
    project = projects[0]
    return {
        "global_id": _text(project.GlobalId),
        "name": _text(project.Name),
        "long_name": _text(project.LongName),
        "description": _text(project.Description),
        "phase": _text(project.Phase),
    }


def _entity_counts(model: ifcopenshell.file) -> tuple[dict[str, int], int]:
    """Contagem de instâncias por classe exata (sem somar subtipos) e o total do arquivo."""
    counts = Counter()
    for entity_type in model.types():
        counts[entity_type] = len(model.by_type(entity_type, include_subtypes=False))
    ordered = dict(sorted(counts.items(), key=lambda item: (-item[1], item[0])))
    return ordered, sum(counts.values())


def _product_counts(model: ifcopenshell.file) -> dict[str, int]:
    """Elementos físicos e espaciais (subtipos de IfcProduct) por classe, do mais frequente ao menos."""
    counts = Counter(product.is_a() for product in model.by_type("IfcProduct"))
    return dict(sorted(counts.items(), key=lambda item: (-item[1], item[0])))


def inspect_model(model: ifcopenshell.file) -> dict[str, Any]:
    entity_counts, total_entities = _entity_counts(model)
    product_counts = _product_counts(model)
    return {
        "schema": model.schema,
        "schema_identifier": model.schema_identifier,
        "header": _header(model),
        "applications": _applications(model),
        "authors": _authors(model),
        "project": _project(model),
        "total_entities": total_entities,
        "total_products": sum(product_counts.values()),
        "product_counts": product_counts,
        "entity_counts": entity_counts,
    }
