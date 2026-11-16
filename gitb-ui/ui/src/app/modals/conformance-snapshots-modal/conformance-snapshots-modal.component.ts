/*
 * Copyright (C) 2026 European Union
 *
 * Licensed under the EUPL, Version 1.2 or - as soon they will be approved by the European Commission - subsequent
 * versions of the EUPL (the "Licence"); You may not use this work except in compliance with the Licence.
 *
 * You may obtain a copy of the Licence at:
 *
 * https://interoperable-europe.ec.europa.eu/collection/eupl/eupl-text-eupl-12
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the Licence is distributed on an
 * "AS IS" basis, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the Licence for
 * the specific language governing permissions and limitations under the Licence.
 */

import {Component, EventEmitter, Input, OnInit, Output, ChangeDetectionStrategy} from '@angular/core';
import {Observable} from 'rxjs';
import {Constants} from 'src/app/common/constants';
import {BaseComponent} from 'src/app/pages/base-component.component';
import {ConfirmationDialogService} from 'src/app/services/confirmation-dialog.service';
import {ConformanceService} from 'src/app/services/conformance.service';
import {DataService} from 'src/app/services/data.service';
import {PopupService} from 'src/app/services/popup.service';
import {ConformanceSnapshot} from 'src/app/types/conformance-snapshot';
import {DataTranslations} from 'src/app/types/data-translations';
import {TableColumnDefinition} from 'src/app/types/table-column-definition.type';
import {TableColumns} from '../../common/table-columns';
import {NgbActiveModal} from '@ng-bootstrap/ng-bootstrap';

@Component({
    selector: 'app-conformance-snapshots-modal',
    templateUrl: './conformance-snapshots-modal.component.html',
    styleUrls: ['./conformance-snapshots-modal.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class ConformanceSnapshotsModalComponent extends BaseComponent implements OnInit {


  @Input() communityId!: number
  @Input() currentlySelectedSnapshot?: number
  @Output() select = new EventEmitter<ConformanceSnapshot|undefined>()

  snapshots?: ConformanceSnapshot[]
  visibleSnapshots?: ConformanceSnapshot[]
  snapshotColumns: TableColumnDefinition[] = [
    { field: 'labelToDisplay', title: this.i18n.t('common.term.label') },
    { field: 'snapshotTime', title: this.i18n.t('snapshots.snapshotTime'), headerClass: 'th-min centered', cellClass: 'td-min centered', order:'desc', tag: true, tagIcon: Constants.BUTTON_ICON.TIME },
    TableColumns.flag('hidden', Constants.BUTTON_ICON.HIDE, this.i18n.t('common.term.hidden'))
  ]
  snapshotsStatus = {status: Constants.STATUS.NONE}
  snapshotToEdit?: Partial<ConformanceSnapshot>
  savePending = false
  editMode = false
  publicView = false
  snapshotFilter?: string
  refreshSnapshots = new EventEmitter<void>()

  constructor(
    private readonly modalInstance: NgbActiveModal,
    private readonly conformanceService: ConformanceService,
    private readonly popupService: PopupService,
    private readonly confirmationDialogService: ConfirmationDialogService,
    public readonly dataService: DataService
  ) { super() }

  ngOnInit(): void {
    this.loadSnapshots()
  }

  private loadSnapshots() {
    this.snapshotFilter = undefined
    this.snapshots = []
    this.visibleSnapshots = []
    this.snapshotsStatus.status = Constants.STATUS.PENDING
    this.conformanceService.getConformanceSnapshots(this.communityId, true)
    .subscribe((data) => {
      this.snapshots = data.snapshots
      this.snapshots.unshift({
        id: -1,
        label: this.dataService.latestConformanceStatusLabel(),
        publicLabel: data.latest,
        hidden: false,
        latest: true,
        // The translations of the label of the latest status are those of its public label.
        translations: { publicLabel: data.latestTranslations?.['latestStatusLabel'] ?? {} }
      })
      this.togglePublicView()
      this.visibleSnapshots = this.snapshots
    }).add(() => {
      this.snapshotsStatus.status = Constants.STATUS.FINISHED
    })
  }

  selectSnapshot(snapshot: ConformanceSnapshot) {
    if (snapshot.latest) {
      this.select.emit()
    } else {
      this.select.emit(snapshot)
    }
    this.close()
  }

  editSnapshot(snapshot: Partial<ConformanceSnapshot>) {
    this.snapshotToEdit = {
      id: snapshot.id,
      label: snapshot.label,
      publicLabel: snapshot.publicLabel,
      snapshotTime: snapshot.snapshotTime,
      hidden: snapshot.hidden,
      sameLabel: snapshot.hidden || snapshot.publicLabel == undefined,
      latest: snapshot.latest,
      apiKey: snapshot.apiKey,
      translations: snapshot.translations ? structuredClone(snapshot.translations) : undefined
    }
    this.editMode = true
    if (!snapshot.latest) {
      this.dataService.focus("label")
    } else if (!snapshot.sameLabel) {
      this.dataService.focus("publicLabel")
    }
  }

  /** The translations of the label, shown to users when the snapshot has no public label of its own. */
  get labelTranslations(): Record<string, string> {
    return this.snapshotToEdit?.translations?.['label'] ?? {}
  }

  set labelTranslations(translations: Record<string, string>) {
    if (this.snapshotToEdit) {
      this.snapshotToEdit.translations = { ...(this.snapshotToEdit.translations ?? {}), label: translations }
    }
  }

  get publicLabelTranslations(): Record<string, string> {
    return this.snapshotToEdit?.translations?.['publicLabel'] ?? {}
  }

  set publicLabelTranslations(translations: Record<string, string>) {
    if (this.snapshotToEdit) {
      this.snapshotToEdit.translations = { ...(this.snapshotToEdit.translations ?? {}), publicLabel: translations }
    }
  }

  /** The translations to save: those of the public label are dropped if the snapshot has no public label of its own. */
  private translationsToSave(): DataTranslations|undefined {
    if (!this.dataService.dataTranslationsSupported) return undefined
    const translations: DataTranslations = { ...(this.snapshotToEdit?.translations ?? {}) }
    if (this.snapshotToEdit?.hidden || this.snapshotToEdit?.sameLabel) {
      translations['publicLabel'] = {}
    }
    return translations
  }

  createSnapshot() {
    this.editSnapshot({
      hidden: true
    })
  }

  deleteSnapshot(snapshot: ConformanceSnapshot) {
    this.confirmationDialogService.confirmedDangerous(this.i18n.t('snapshots.deleteTitle'), this.i18n.t('snapshots.deleteMessage'), this.i18n.t('common.button.delete'), this.i18n.t('common.button.cancel'), Constants.BUTTON_ICON.DELETE)
    .subscribe(() => {
      snapshot.deletePending = true
      this.conformanceService.deleteConformanceSnapshot(snapshot.id)
      .subscribe(() => {
        if (this.currentlySelectedSnapshot != undefined && this.currentlySelectedSnapshot == snapshot.id) {
          this.select.emit()
        }
        this.popupService.success(this.i18n.t('snapshots.deleted'))
        this.loadSnapshots()
      }).add(() => {
        snapshot.deletePending = true
      })
    })
  }

  saveDisabled() {
    return !(
      this.textProvided(this.snapshotToEdit?.label) &&
      (this.snapshotToEdit?.hidden || this.snapshotToEdit?.sameLabel || this.textProvided(this.snapshotToEdit?.publicLabel))
    )
  }

  saveSnapshot() {
    if (!this.saveDisabled()) {
      let action: Observable<any>
      let successMessage: string
      if (this.snapshotToEdit?.id != undefined) {
        // Edit case.
        if (this.snapshotToEdit.latest) {
          // Latest status.
          let labelToSet: string|undefined
          if (!this.snapshotToEdit.sameLabel) {
            labelToSet = this.snapshotToEdit.publicLabel
          }
          // The translations of the label of the latest status are recorded for the community (as 'latestStatusLabel').
          const translations = this.translationsToSave()
          action = this.conformanceService.setLatestConformanceStatusLabel(this.communityId, labelToSet, translations ? { latestStatusLabel: translations['publicLabel'] ?? {} } : undefined)
          successMessage = this.i18n.t('snapshots.labelUpdated')
        } else {
          // Snapshot.
          action = this.conformanceService.editConformanceSnapshot(this.snapshotToEdit!.id!, this.snapshotToEdit!.label!, this.snapshotToEdit.publicLabel, !this.snapshotToEdit!.hidden!, this.translationsToSave())
          successMessage = this.i18n.t('snapshots.updated')
        }
      } else {
        // Create case.
        action = this.conformanceService.createConformanceSnapshot(this.communityId, this.snapshotToEdit!.label!, this.snapshotToEdit!.publicLabel, !this.snapshotToEdit!.hidden!, this.translationsToSave())
        successMessage = this.i18n.t('snapshots.created')
      }
      this.savePending = true
      action.subscribe(() => {
        if (this.currentlySelectedSnapshot != undefined
            && this.snapshotToEdit?.id != undefined
            && this.currentlySelectedSnapshot == this.snapshotToEdit?.id!) {
          this.select.emit(this.snapshotToEdit as ConformanceSnapshot)
        }
        this.popupService.success(successMessage)
        this.editMode = false
      }).add(() => {
        this.savePending = false
        this.loadSnapshots()
      })
    }
  }

  cancel() {
    this.editMode = false
  }

  close() {
    this.modalInstance.dismiss()
  }

  applySnapshotFilter() {
    if (this.snapshotFilter == undefined) {
      this.visibleSnapshots = this.snapshots
    } else {
      const filterToApply = this.snapshotFilter.toLowerCase()
      if (this.snapshots) {
        this.visibleSnapshots = this.snapshots.filter((snapshot) => {
          return snapshot.label.toLowerCase().includes(filterToApply) || (!snapshot.hidden && snapshot.publicLabel != undefined && snapshot.publicLabel.toLowerCase().includes(filterToApply))
        })
      } else {
        this.visibleSnapshots = undefined
      }
    }
  }

  deleteVisibleForSnapshot(snapshot: ConformanceSnapshot) {
    return !snapshot.latest
  }

  togglePublicView() {
    if (this.snapshots) {
      for (let snapshot of this.snapshots) {
        snapshot.labelToDisplay = snapshot.label
        if (this.publicView && !snapshot.hidden && snapshot.publicLabel != undefined) {
          snapshot.labelToDisplay = snapshot.publicLabel
        }
      }
      this.refreshSnapshots.emit()
    }
  }

}
