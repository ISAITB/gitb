ALTER TABLE `communitylabels` ADD COLUMN `language` VARCHAR(10) NOT NULL DEFAULT '';
ALTER TABLE `communitylabels` DROP PRIMARY KEY, ADD PRIMARY KEY (`community`, `label_type`, `language`);
