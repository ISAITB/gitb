Tá an tseirbhís ríomhphoist (SMTP) **díchumasaithe** faoi láthair. Ós rud é go bhfuil tú ag rith i **mód táirgthe**, ba mhaith an rud é smaoineamh ar ríomhphoist a chumasú.

I gcás cás den Test Bed atá ag rith i **mód táirgthe**, d'fhéadfadh sé a bheith inmhianaithe ríomhphoist a chumasú, go háirithe chun ligean d'úsáideoirí gné **déan teagmháil le tacaíocht** an Test Bed a úsáid.

#### Conas an tseirbhís a chumasú?

Chun do shocruithe ríomhphoist a fheiceáil, a bhainistiú agus a thástáil, téigh go dtí an [scáileán riaracháin córais](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings).

Nó is féidir leat socruithe ríomhphoist a shocrú trí athróga timpeallachta atá socraithe ar an gcomhpháirt `gitb-ui` mar seo a leanas:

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

Tá tuilleadh eolais maidir leis na hathróga timpeallachta atá ar fáil sa [roinn a bhaineann le ríomhphost](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/index.html#email-notifications-and-support)
den [treoir suiteála táirgthe](https://www.itb.ec.europa.eu/docs/guides/latest/installingTheTestBedProduction/).
