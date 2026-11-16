Uzticamais laikspiedolu pakalpojums ir **iespējots** un **darbojas**, taču laikspiedolos, ko tas nodrošina, **nav iekļauts pakalpojuma sertifikāts**. Tajā pašā laikā Test Bed ir konfigurēts iekļaut PDF parakstos ilgtermiņa validācijas datus (vides mainīgais `SIGNATURE_LT_ENABLED` ir iestatīts uz `true`).

#### Kāda ir ietekme?

Ilgtermiņa validācijas dati (sertifikāti un atsaukšanas informācija, kā rezultātā parakstiem ir PAdES **B-LT** līmenis) tiek apkopoti arī pakalpojuma sertifikātam, kas izdeva uzticamo laikspiedolu. Tā kā pakalpojums nenodrošina savu sertifikātu, **laikspiedolam nevar pievienot validācijas datus**. PDF ziņojumi, kas konfigurēti ar digitālo parakstu iekļaušanu, joprojām tiks ģenerēti un parakstīti, ar uzticamu laikspiedolu un parakstīšanas sertifikāta validācijas datiem. Tomēr validatori, kas citādi nevar iegūt laikspiedolu pakalpojuma sertifikātu, var nespēt pārbaudīt laikspiedolu. Digitālie paraksti ir neobligāti, tāpēc tas nekādā veidā neietekmē Test Bed darbību.

#### Kā to novērst?

Laikspiedolu pieprasījumi vienmēr lūdz pakalpojumu iekļaut savu sertifikātu, tāpēc tā ir jūsu izmantotā pakalpojuma izvēle. Jums jāizmanto pakalpojums, kas iekļauj savu sertifikātu izdotajos laikspiedolos, vai, ja ilgtermiņa validācijas dati nav nepieciešami, jāiestata `SIGNATURE_LT_ENABLED` uz `false`. Pakalpojums ir konfigurēts šādi (visi iestatījumi ir komponenta `gitb-ui` vides mainīgie):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekundes
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

Plašāku informāciju par uzstādīšanu skatiet [laikspiedolu sadaļā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps) [produkcijas instalēšanas rokasgrāmatā](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
