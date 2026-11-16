Οι επανακλήσεις από [προσαρμοσμένες υπηρεσίες υποστήριξης δοκιμών](https://www.itb.ec.europa.eu/docs/services/latest/) είναι **ενεργοποιημένες** και απαιτούν την παρουσίαση έγκυρων **κλειδιών API**. Οι επανακλήσεις αυτές γίνονται κατά τις εκτελέσεις δοκιμών για να:

- Ειδοποιούν τη μηχανή δοκιμών να ολοκληρώσει εκκρεμή βήματα `receive` (ή βήματα `interact` με ενεργοποιημένο χειριστή).
- Στέλνουν μηνύματα προς προσθήκη στο **αρχείο καταγραφής εκτέλεσης δοκιμής**.

Η τρέχουσα διαμόρφωση σημαίνει ότι:

- Επανακλήσεις REST: %s.
- Επανακλήσεις SOAP: %s.
- Οι υπηρεσίες υποστήριξης δοκιμών πρέπει να περιλαμβάνουν την κεφαλίδα HTTP `ITB-API-KEY` με έγκυρο κλειδί API για να κάνουν επανακλήσεις.

#### Πώς διαχειρίζονται οι ρυθμίσεις επανάκλησης;

Για να δείτε και να διαχειριστείτε τις ρυθμίσεις επανάκλησης των υπηρεσιών υποστήριξης δοκιμών, μεταβείτε στην [οθόνη διαχείρισης συστήματος](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Εναλλακτικά, μπορείτε να διαχειριστείτε τις επανακλήσεις μέσω μεταβλητών περιβάλλοντος του υποσυστήματος `gitb-ui` ως εξής:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - TEST_SERVICE_CALLBACKS_ENABLED=true
     - TEST_SERVICE_CALLBACKS_SOAP_ENABLED=false
     - TEST_SERVICE_CALLBACKS_REST_ENABLED=true
     - TEST_SERVICE_CALLBACKS_API_KEYS_ENABLED=true
  ...
```

Περισσότερες πληροφορίες σχετικά με τις διαθέσιμες μεταβλητές περιβάλλοντος διατίθενται στον [οδηγό εγκατάστασης παραγωγής](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#configuration-properties).
