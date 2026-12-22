import ifcopenshell

from app.inspection import inspect_model


def test_extracts_schema_header_application_and_authors(small_ifc):
    result = inspect_model(ifcopenshell.open(str(small_ifc)))

    assert result["schema"] == "IFC4"
    assert result["header"]["name"] == "pequeno-ifc4.ifc"
    assert result["header"]["authors"] == ["Ana Souza"]
    assert result["header"]["organizations"] == ["Escritorio Exemplo"]
    assert result["header"]["originating_system"] == "Ferramenta Exemplo 2026"
    assert result["header"]["description"] == ["ViewDefinition [ReferenceView_V1.2]"]
    assert result["applications"] == [
        {
            "name": "Ferramenta Exemplo",
            "version": "2026.1",
            "identifier": "FERR-EX",
            "developer": "Fornecedor Exemplo",
        }
    ]
    assert result["authors"] == [{"person": "Ana Souza", "organization": "Escritorio Exemplo"}]
    assert result["project"]["name"] == "Edificio Aurora"
    assert result["project"]["phase"] == "Executivo"


def test_counts_products_and_entities(small_ifc):
    result = inspect_model(ifcopenshell.open(str(small_ifc)))

    assert result["product_counts"] == {
        "IfcWall": 3,
        "IfcBuildingStorey": 2,
        "IfcBuilding": 1,
        "IfcDoor": 1,
        "IfcSite": 1,
        "IfcSlab": 1,
    }
    assert result["total_products"] == 9
    assert result["entity_counts"]["IfcRelAggregates"] == 3
    assert result["entity_counts"]["IfcOrganization"] == 2
    assert result["total_entities"] == 23


def test_model_without_project_or_owner_history():
    model = ifcopenshell.file(schema="IFC2X3")
    model.createIfcWall(ifcopenshell.guid.new())

    result = inspect_model(model)

    assert result["schema"] == "IFC2X3"
    assert result["project"] is None
    assert result["authors"] == []
    assert result["applications"] == []
    assert result["product_counts"] == {"IfcWall": 1}
