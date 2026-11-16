Η υπηρεσία ηλεκτρονικού ταχυδρομείου (SMTP) είναι προς το παρόν **απενεργοποιημένη**. Δεδομένου ότι εκτελείτε σε **λειτουργία παραγωγής**,
αξίζει να εξετάσετε το ενδεχόμενο ενεργοποίησης του ηλεκτρονικού ταχυδρομείου.

Για μια εγκατάσταση του Test Bed που εκτελείται σε **λειτουργία παραγωγής**, η ενεργοποίηση του ηλεκτρονικού ταχυδρομείου μπορεί να είναι επιθυμητή, ιδίως για να μπορούν οι χρήστες να χρησιμοποιούν
τη λειτουργία **επικοινωνίας με την υποστήριξη** του Test Bed.

#### Πώς ενεργοποιείται η υπηρεσία;

Για να δείτε, να διαχειριστείτε και να δοκιμάσετε τις ρυθμίσεις ηλεκτρονικού ταχυδρομείου σας, μεταβείτε στην [οθόνη διαχείρισης συστήματος](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Εναλλακτικά, μπορείτε να ορίσετε τις ρυθμίσεις ηλεκτρονικού ταχυδρομείου μέσω μεταβλητών περιβάλλοντος του υποσυστήματος `gitb-ui` ως εξής:

```
...
services:
  ...
  gitb-ui:
    ...
    environment:
     - EMAIL_ENABLED=true
     - EMAIL_SMTP_HOST=mail.my.org
     - EMAIL_SMTP_PORT=25
     - EMAIL_SMTP_AUTH_ENABLED=true
     - EMAIL_SMTP_AUTH_USERNAME=a_username
     - EMAIL_SMTP_AUTH_PASSWORD=a_password
     - EMAIL_FROM=contact@my.org
     - EMAIL_TO=support@my.org
  ...
```

Περισσότερες πληροφορίες σχετικά με τις διαθέσιμες μεταβλητές περιβάλλοντος διατίθενται στην [ενότητα σχετικά με το ηλεκτρονικό ταχυδρομείο](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
του [οδηγού εγκατάστασης παραγωγής](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
