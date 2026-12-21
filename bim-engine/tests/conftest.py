from pathlib import Path

import pytest

FIXTURES = Path(__file__).parent / "fixtures"


@pytest.fixture
def small_ifc() -> Path:
    return FIXTURES / "pequeno-ifc4.ifc"
