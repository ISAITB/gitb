Die Kommunikation der Benutzeroberfläche wird **verzögert**. Dies bedeutet, dass die Komponente `gitb-ui` eine Verbindung über Server-Sent Events
zu ihrem Frontend (das im Browser des Benutzers läuft) öffnen kann, die gesendeten Ereignisse aber nicht sofort zugestellt werden.

#### Welche Auswirkungen hat das?

Aktualisierungen laufender Testsitzungen (z. B. der Fortschritt von Testschritten oder Anforderungen zur Eingabe durch den Benutzer) erreichen die
Benutzeroberfläche verspätet oder gebündelt. Werden Tests interaktiv über die Benutzeroberfläche ausgeführt, können sie hängen bleiben oder mit langen
Verzögerungen fortschreiten. Beachten Sie, dass Tests weiterhin ausgeführt werden können, ohne auf diese Kommunikation angewiesen zu sein:
* Über die Benutzeroberfläche, indem Sie die Tests im **Hintergrund** starten.
* Über die **REST-API** (sofern aktiviert).

#### Wie lässt sich das beheben?

Dies liegt in der Regel an einem **Reverse-Proxy** (oder einer anderen Netzwerkkomponente) zwischen den Benutzern und der
Komponente `gitb-ui`, der Antworten zwischenspeichert. Sie müssen die Pufferung von Antworten für die Pfade des Test Bed deaktivieren, zum Beispiel:
* Bei **nginx** setzen Sie `proxy_buffering off;` (der Test Bed sendet außerdem einen Antwort-Header `X-Accel-Buffering: no`, der die Pufferung für nginx
  standardmäßig abschaltet, sofern der Proxy diesen nicht über `proxy_ignore_headers` ignoriert).
* Bei **Apache HTTP Server** verwenden Sie `flushpackets=on` in der Definition von `ProxyPass`.
* Bei **HAProxy** verwenden Sie `option http-buffer-request` nicht und stellen sicher, dass auf Antworten vom Typ `text/event-stream`
  keine Komprimierung angewendet wird.
* Bei **Ingress-Controllern von Kubernetes** wenden Sie die entsprechenden Annotationen an, um die Pufferung des Proxys zu deaktivieren.

Stellen Sie außerdem sicher, dass für Antworten vom Typ `text/event-stream` keine Komprimierung (z. B. gzip) durch den Proxy aktiviert ist.

Weitere Informationen finden Sie im [Installationsleitfaden für den Produktivbetrieb](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/), insbesondere im Abschnitt
[Konfiguration eines Reverse-Proxys](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#step-7-configure-reverse-proxy).
