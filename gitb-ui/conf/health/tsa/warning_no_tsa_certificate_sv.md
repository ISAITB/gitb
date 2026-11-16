Tjänsten för betrodda tidsstämplar är **aktiverad** och **fungerar**, men tidsstämplarna den tillhandahåller **innehåller inte tjänstens certifikat**. Samtidigt är Test Bed konfigurerad att inkludera data för långtidsvalidering i PDF-signaturer (miljövariabeln `SIGNATURE_LT_ENABLED` är satt till `true`).

#### Vad är konsekvensen?

Data för långtidsvalidering (certifikat och återkallelseinformation, vilket ger signaturer på PAdES-nivån **B-LT**) samlas också in för certifikatet från tjänsten som utfärdade den betrodda tidsstämpeln. Eftersom tjänsten inte tillhandahåller sitt certifikat **kan inga valideringsdata läggas till för tidsstämpeln**. PDF-rapporter som är konfigurerade att inkludera digitala signaturer kommer fortfarande att genereras och signeras, med en betrodd tidsstämpel och valideringsdata för signeringscertifikatet. Validerare som inte annars kan hämta certifikatet för tidsstämpeltjänsten kan dock få svårt att verifiera tidsstämpeln. Digitala signaturer är valfria, så detta påverkar inte Test Bed-driften på något sätt.

#### Hur åtgärdas detta?

Tidsstämpelförfrågningarna ber alltid tjänsten att inkludera sitt certifikat, så detta är ett val som gäller den tjänst du använder. Du bör antingen använda en tjänst som inkluderar sitt certifikat i de tidsstämplar den utfärdar eller, om data för långtidsvalidering inte behövs, sätta `SIGNATURE_LT_ENABLED` till `false`. Tjänsten är för närvarande konfigurerad på följande sätt (alla inställningar är miljövariabler för komponenten `gitb-ui`):

* `TSA_SERVER_URL`: `%1$s`
* `TSA_SERVER_TIMEOUT`: %2$s sekunder
* `TSA_SERVER_AUTH_ENABLED`: %3$s
* `TSA_SERVER_POLICY_OID`: %4$s

För mer information om uppsättningen kan du även se [avsnittet om tidsstämplar](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#conformance-certificate-timestamps)
i [installationsguiden för produktion](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
