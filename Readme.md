# EndpointTest

Ein leichtgewichtiges, datengetriebenes Framework für automatisierte HTTP-API-Tests auf Basis von **Java 21**, **JUnit 5 (`@TestFactory`)**, **Jackson (YAML/JSON)**, **Jayway JsonPath** und dem nativen JDK-`HttpClient`.

Alle zu testenden Endpunkte, Request-Parameter, Header, Payloads sowie Erwartungen (HTTP-Statuscodes, Antwortzeiten, JSON-Pfade, Array-Größen und Paging) werden deklarativ in einer YAML-Datei gepflegt – ohne für jeden Endpunkt eigenen Java-Testcode schreiben zu müssen.

---

## Inhaltsverzeichnis

1. [Projektstruktur](#projektstruktur)
2. [Voraussetzungen & Schnellstart](#voraussetzungen--schnellstart)
3. [Maven-Aufrufe & `-D`-Parameter](#maven-aufrufe--d-parameter)
4. [Aufbau & Optionen der `endpoints.yml`](#aufbau--optionen-der-endpointsyml)
5. [Beispiele für `endpoints.yml`](#beispiele-für-endpointsyml)
6. [Konsolenausgabe](#konsolenausgabe)

---

## Projektstruktur

```text
EndpointTest/
├── pom.xml
├── README.md
└── src/
    └── test/
        ├── java/
        │   └── com/
        │       └── example/
        │           └── endpointtest/
        │               ├── EndpointTestConfig.java       # Liest -D Properties & Env-Variablen
        │               ├── EndpointDefinition.java       # Datenmodell für YAML-Einträge
        │               ├── EndpointCatalogLoader.java    # Lädt YAML aus Classpath oder Dateisystem
        │               └── DynamicHttpEndpointsTest.java # Generiert & führt JUnit-5-Tests aus
        └── resources/
            └── endpoints.yml                             # Endpunkt-Katalog & Testdefinitionen
```

---

## Voraussetzungen & Schnellstart

- **Java 21** oder neuer
- **Maven** bzw. der enthaltene Maven Wrapper (`./mvnw` unter Linux/macOS/Git Bash oder `mvnw.cmd` unter Windows)

Alle in `src/test/resources/endpoints.yml` definierten Endpunkte ausführen:

```bash
./mvnw test -Dtest=DynamicHttpEndpointsTest -Dendpoints.file=classpath:endpoints.yml
```

---

## Maven-Aufrufe & `-D`-Parameter

Die Testausführung lässt sich flexibel über Maven System-Properties (`-D...`) oder alternativ über Umgebungsvariablen steuern. Das ist besonders hilfreich für den Wechsel zwischen lokaler Entwicklung, Staging-Umgebungen, Jenkins-Pipelines und Kubernetes.

### Übersicht der Parameter

| `-D`-Parameter | Umgebungsvariable | Standardwert | Beschreibung |
| :--- | :--- | :--- | :--- |
| `-Dtarget.baseUrl` | `TARGET_BASE_URL` | `http://localhost:8080` | Zentrale Basis-URL für alle Endpunkte, die keine eigene `baseUrl` definiert haben. |
| `-Dendpoints.file` | `ENDPOINTS_FILE` | `classpath:endpoints.yml` | Pfad zur YAML-Testdatei. Unterstützt `classpath:...` sowie reguläre Dateipfade (z. B. `/config/k8s-endpoints.yml`). |
| `-Dendpoints.tags` | `ENDPOINTS_TAGS` | *(alle)* | Kommagetrennte Liste von Tags. Es werden nur Endpunkte ausgeführt, die mindestens einen dieser Tags besitzen. |
| `-Dendpoints.include` | – | *(alle)* | Kommagetrennte Liste von Endpunkt-IDs (`id`). Führt gezielt nur die angegebenen Endpunkte aus. |
| `-Dauth.bearerToken` | `AUTH_BEARER_TOKEN` | *(keins)* | Setzt automatisch den Header `Authorization: Bearer <token>` für alle Requests. |

### Praxisbeispiele für Maven-Aufrufe

**1. Alle Tests mit Standard-Katalog ausführen:**
```bash
./mvnw test -Dtest=DynamicHttpEndpointsTest
```

**2. Gegen eine andere Umgebung (z. B. Test-Cluster oder Kubernetes-Service) testen:**
```bash
./mvnw test -Dtest=DynamicHttpEndpointsTest \
  -Dtarget.baseUrl=https://mein-service.test.example.com
```

**3. Nur bestimmte Tags ausführen (z. B. nur lesende `GET`-Requests oder `smoke`-Tests):**
```bash
./mvnw test -Dtest=DynamicHttpEndpointsTest \
  -Dendpoints.tags=read,smoke
```

**4. Gezielt einzelne Endpunkte anhand ihrer `id` testen:**
```bash
./mvnw test -Dtest=DynamicHttpEndpointsTest \
  -Dendpoints.include=get-posts-by-user,post-create-post
```

**5. Externe YAML-Datei (z. B. aus einer ConfigMap oder Jenkins-Workspace) und Bearer-Token verwenden:**
```bash
./mvnw test -Dtest=DynamicHttpEndpointsTest \
  -Dendpoints.file=/opt/configs/prod-smoke-endpoints.yml \
  -Dtarget.baseUrl=https://api.prod.example.com \
  -Dauth.bearerToken=eyJhbGciOiJIUzI1NiIs...
```

---

## Aufbau & Optionen der `endpoints.yml`

Eine YAML-Datei besteht aus einer optionalen globalen `baseUrl` sowie der Liste `endpoints`.

### Globale Optionen (Root-Ebene)

| Feld | Typ | Pflicht | Beschreibung |
| :--- | :--- | :--- | :--- |
| `baseUrl` | `String` | Nein | Standard-Basis-URL für alle Endpunkte in dieser Datei (wird genutzt, wenn am Endpunkt selbst keine `baseUrl` steht und `-Dtarget.baseUrl` nicht greift). |
| `endpoints` | `List` | **Ja** | Liste der zu testenden Endpunkt-Definitionen. |

### Optionen pro Endpunkt (`endpoints[]`)

| Feld | Typ | Pflicht | Standard | Beschreibung |
| :--- | :--- | :--- | :--- | :--- |
| `id` | `String` | **Ja** | – | Eindeutiger Bezeichner des Tests (wird im Report und für `-Dendpoints.include` genutzt). |
| `description` | `String` | Nein | – | Lesbare Beschreibung des Testfalls. |
| `method` | `String` | Nein | `GET` | HTTP-Methode (`GET`, `POST`, `PUT`, `PATCH`, `DELETE`). |
| `baseUrl` | `String` | Nein | global / `-Dtarget.baseUrl` | Überschreibt die Basis-URL gezielt für diesen einzelnen Endpunkt. |
| `path` | `String` | **Ja** | – | Relativer Pfad zum Endpunkt (z. B. `/api/users/{id}`). |
| `tags` | `List<String>` | Nein | `[]` | Frei wählbare Schlagwörter zur Gruppierung und Filterung über `-Dendpoints.tags`. |
| `pathParams` | `Map<String, String>` | Nein | `{}` | Ersetzt `{platzhalter}` im `path` (inkl. URL-Encoding). |
| `queryParams` | `Map<String, String>` | Nein | `{}` | Hängt Query-Parameter (`?key=value&...`) URL-encoded an die URL an. |
| `headers` | `Map<String, String>` | Nein | `{}` | Zusätzliche HTTP-Header (z. B. `Accept`, `X-Api-Key`). |
| `contentType` | `String` | Nein | `application/json` | `Content-Type`-Header für Requests mit Body (`POST`, `PUT`, `PATCH`, `DELETE`). |
| `body` | `String` | Nein | – | Request-Payload (z. B. mehrzeiliger JSON-Block mit `|`). |
| `expectedStatus` | `Integer` | Nein | `200` | Erwarteter HTTP-Statuscode (z. B. `200`, `201`, `204`, `400`, `404`). |
| `maxResponseTimeMs` | `Long` | Nein | – | Maximal erlaubte Antwortzeit in Millisekunden. |
| `requiredJsonPaths` | `List<String>` | Nein | `[]` | Liste von Jayway-JsonPath-Ausdrücken, die in der Antwort existieren und nicht `null` sein müssen. |
| `arrayExpectation` | `Object` | Nein | – | Validiert die Anzahl der Elemente in einem JSON-Array (Details siehe unten). |
| `paging` | `Object` | Nein | – | Prüft paginierte Listen-Endpunkte inklusive Folgeseite (Details siehe unten). |

### Optionen für `arrayExpectation`

Damit lässt sich prüfen, ob ein JSON-Array in der Antwort eine exakte, minimale oder maximale Elementanzahl besitzt:

| Feld | Typ | Standard | Beschreibung |
| :--- | :--- | :--- | :--- |
| `arrayPath` | `String` | `$` | JsonPath zum Array (z. B. `$` für ein Root-Array oder `$.ids` / `$.content` für verschachtelte Arrays). |
| `exactCount` | `Integer` | – | Erwartete exakte Anzahl an Elementen. |
| `minCount` | `Integer` | – | Mindestanzahl an Elementen (`>= minCount`). |
| `maxCount` | `Integer` | – | Maximalanzahl an Elementen (`<= maxCount`). |

### Optionen für `paging`

Für paginierte `GET`-Endpunkte (z. B. Spring Data `Page`):

| Feld | Typ | Beschreibung |
| :--- | :--- | :--- |
| `enabled` | `Boolean` | Aktiviert die Paging-Prüfung (`true` / `false`). |
| `pageParam` | `String` | Name des Query-Parameters für die Seitennummer (z. B. `page`). |
| `sizeParam` | `String` | Name des Query-Parameters für die Seitengröße (z. B. `size`). |
| `pageSize` | `Integer` | Erwartete maximale Elementanzahl pro Seite. |
| `maxPagesToCheck` | `Integer` | Bei Wert `> 1` wird automatisch Seite `1` nachgeladen und geprüft, sofern `totalElements > pageSize` ist. |
| `itemsPath` | `String` | JsonPath zum Array der Seitenelemente (z. B. `$.content`). |
| `totalElementsPath` | `String` | JsonPath zur Gesamtanzahl der Elemente (z. B. `$.totalElements`). |

---

## Beispiele für `endpoints.yml`

```yaml
baseUrl: "https://jsonplaceholder.typicode.com"

endpoints:
  # 1. GET mit Query-Parametern, Antwortzeit-Limit, JsonPath und exakter Array-Größe
  - id: "get-posts-by-user"
    description: "Lädt alle Posts von User 1 und prüft Struktur sowie Anzahl"
    method: "GET"
    path: "/posts"
    tags: ["read", "get", "smoke"]
    queryParams:
      userId: "1"
    expectedStatus: 200
    maxResponseTimeMs: 3000
    requiredJsonPaths:
      - "$[0].id"
      - "$[0].userId"
      - "$[0].title"
    arrayExpectation:
      arrayPath: "$"
      exactCount: 10

  # 2. GET auf ein verschachteltes Array (z. B. {"ids": [2, 3, 4, 5]})
  - id: "get-ids-object"
    description: "Prüft verschachteltes Array 'ids'"
    method: "GET"
    baseUrl: "http://localhost:8080"
    path: "/api/items/ids"
    tags: ["read", "get", "local"]
    expectedStatus: 200
    requiredJsonPaths:
      - "$.ids"
      - "$.ids[0]"
    arrayExpectation:
      arrayPath: "$.ids"
      minCount: 1
      maxCount: 50

  # 3. POST mit JSON-Body und Status 201
  - id: "post-create-post"
    description: "Erstellt einen neuen Eintrag"
    method: "POST"
    path: "/posts"
    tags: ["write", "post"]
    headers:
      Accept: "application/json"
    expectedStatus: 201
    body: |
      {
        "title": "Neuer Beitrag",
        "body": "Inhalt des Beitrags",
        "userId": 1
      }
    requiredJsonPaths:
      - "$.id"
      - "$.title"

  # 4. PUT mit Path-Parameter
  - id: "put-replace-post"
    description: "Ersetzt einen bestehenden Eintrag vollständig"
    method: "PUT"
    path: "/posts/{id}"
    pathParams:
      id: "1"
    tags: ["write", "put"]
    expectedStatus: 200
    body: |
      {
        "id": 1,
        "title": "Aktualisierter Titel",
        "body": "Aktualisierter Text",
        "userId": 1
      }
    requiredJsonPaths:
      - "$.id"
      - "$.title"

  # 5. PATCH mit Path-Parameter
  - id: "patch-update-post"
    description: "Aktualisiert nur den Titel eines Eintrags"
    method: "PATCH"
    path: "/posts/{id}"
    pathParams:
      id: "1"
    tags: ["write", "patch"]
    expectedStatus: 200
    body: |
      {
        "title": "Teilweise geändert"
      }
    requiredJsonPaths:
      - "$.id"
      - "$.title"

  # 6. DELETE mit Path-Parameter
  - id: "delete-post"
    description: "Löscht einen Eintrag"
    method: "DELETE"
    path: "/posts/{id}"
    pathParams:
      id: "1"
    tags: ["write", "delete"]
    expectedStatus: 200
```

---

## Konsolenausgabe

Während des Testlaufs protokolliert `DynamicHttpEndpointsTest` für jeden ausgeführten Endpunkt die verwendete HTTP-Methode, die aufgelöste Ziel-URL, den Statuscode, die Antwortzeit sowie das Ergebnis (`[OK]` oder `[FAIL]`):

```text
[OK]   GET    https://jsonplaceholder.typicode.com/posts?userId=1        (Status: 200, 148 ms) - get-posts-by-user
[OK]   POST   https://jsonplaceholder.typicode.com/posts                 (Status: 201, 215 ms) - post-create-post
[FAIL] GET    http://localhost:8080/api/items/ids                        -> Pfad '$.ids[0]' fehlt in Antwort von Endpunkt 'get-ids-object'
```