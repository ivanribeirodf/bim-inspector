# Requisitos BIM

Documento a ser completado com o especialista BIM do projeto.

## Formatos

- IFC 2x3 e IFC 4 (suportados pelo IfcOpenShell). Definir se IFC 4.3 entra no MVP.
- BCF a partir da versão 3 (BIM Collaboration).

## Validação inicial do arquivo (MVP)

- Não confiar só na extensão `.ifc`: conferir cabeçalho `ISO-10303-21` e esquema declarado.
- Limite de tamanho por arquivo (inicialmente 500 MB, configurável em `UPLOAD_MAX_FILE_SIZE`).
- Processamento isolado no BIM Engine, com limite de memória e CPU.

## Extração de dados (MVP)

- Metadados do modelo: esquema, aplicação de origem, autor, data.
- Contagem de elementos por classe IFC (`IfcWall`, `IfcSlab`, `IfcDoor`, ...).
- Propriedades por elemento (Psets e Qsets).

## Regras de validação (versão 2)

A definir com o especialista BIM. Exemplos:

- Propriedades obrigatórias por classe (ex.: `Pset_WallCommon.FireRating` em `IfcWall`).
- Valores ausentes ou fora de domínio.
- Classificação presente e válida.

## Arquivos de teste

Usar apenas modelos IFC com autorização de uso. Registrar aqui a origem e a licença de cada um.
