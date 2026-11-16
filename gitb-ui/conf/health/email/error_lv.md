E-pasta (SMTP) pakalpojums ir iespējots, taču nedarbojas pareizi. Pakalpojuma pārbaudē tika ziņota šāda kļūda:
```
%s
```

#### Kāda ir ietekme?

Test Bed darbība turpināsies neatkarīgi no tā, vai saistīto e-pasta ziņojumu sūtīšana neizdodas. Tomēr ir
gadījumi, kad tas var radīt problēmas:

* Netiks nosūtīti administratoru e-pasta ziņojumi, piemēram, pašreģistrācijas paziņojumi un atgādinājumi par testa sesijas ievadi.
* Ja ir iespējota saziņa ar atbalstu (pašlaik: **%s**), lietotāji saņems kļūdas, iesniedzot kontaktu veidlapu.

#### Kā to novērst?

Atveriet [sistēmas administrēšanas ekrānu](https://www.itb.ec.europa.eu/docs/itb-ta/latest/systemAdministration/index.html#manage-configuration-settings) un labojiet pašreizējos e-pasta iestatījumus. E-pastus var
arī īslaicīgi atspējot kā pagaidu risinājumu. Šādā gadījumā paziņojumi netiks sūtīti, un lietotāji vairs neredzēs
saiti **sazināties ar atbalstu**.
