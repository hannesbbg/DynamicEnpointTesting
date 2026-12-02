# EndpointTest

Datengetriebenes HTTP-API-Test-Framework auf Basis von **Java 21**, **JUnit 5 (`@TestFactory` / `DynamicTest`)**, **Jackson (YAML)**, **Jayway JsonPath** und **AssertJ** mit dem nativen JDK `java.net.http.HttpClient`.

## Features

- Zentrale Definition von HTTP-Endpunkten in `endpoints.yml` (`GET`, `POST`, `PUT`, `PATCH`, `DELETE` usw.)
- Flexible `baseUrl`-Steuerung über CLI (`-Dtarget.baseUrl`), Umgebungsvariable (`TARGET_BASE_URL`), Katalog-Header (`baseUrl` oben in der YAML) oder pro Endpunkt
- Pfad-Parameter (`{id}`), Query-Parameter, individuelle Header und optionales Bearer-Token
- Validierung von HTTP-Statuscode, maximaler Antwortzeit (`maxResponseTimeMs`), JSON-Struktur, existierenden JSONPaths (`requiredJsonPaths`, inkl. Feldern mit `null`-Wert), exakten Werten (`expectedJsonValues`, inkl. `null`, `"{}"` und `"[]"`), Array-Größen (`arrayExpectation`) sowie Paging (`paging`)
- Übersichtliche Konsolenausgabe mit `[OK]` / `[FAIL]`, HTTP-Methode, vollständiger Ziel-URL, Statuscode und Dauer

## Voraussetzungen

- **Java 21**
- **Maven** bzw. Maven Wrapper (`./mvnw`)

## Maven-Aufrufe mit `-D`-Parametern

| `-D`-Parameter | Env-Variable | Standardwert | Beschreibung |
| --- | --- | --- | --- |
| `-Dtarget.baseUrl` | `TARGET_BASE_URL` | `http://localhost:8080` | Überschreibt die Basis-URL für Endpunkte ohne eigene `baseUrl` |
| `-Dendpoints.file` | `ENDPOINTS_FILE` | `classpath:endpoints.yml` | Pfad zur YAML-Datei (`classpath:...` oder Dateisystempfad) |
| `-Dendpoints.tags` | `ENDPOINTS_TAGS` | *(alle)* | Kommagetrennte Liste von Tags zur Filterung (z. B. `read,get`) |
| `-Dendpoints.include` | – | *(alle)* | Kommagetrennte Liste exakter Endpunkt-`id`s |
| `-Dauth.bearerToken` | `AUTH_BEARER_TOKEN` | *(keines)* | Setzt `Authorization: Bearer <token>` für Requests |

### Beispiele für `mvn` / `./mvnw`-Aufrufe

Alle Endpunkte aus `endpoints.yml` ausführen:

```bash
./mvnw test -Dtest=DynamicHttpEndpointsTest