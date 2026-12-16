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

import {Component, OnDestroy, OnInit, ChangeDetectionStrategy, inject} from '@angular/core';
import {I18nService} from 'src/app/services/i18n.service';
import {DataService} from '../../services/data.service';
import {UserGuideService} from '../../services/user-guide.service';
import {HtmlService} from '../../services/html.service';
import {CustomContentService} from '../../services/custom-content.service';
import {filter, forkJoin, Observable, of, Subscription, switchMap, take} from 'rxjs';
import {AuthProviderService} from '../../services/auth-provider.service';
import {ContactSupportComponent} from 'src/app/modals/contact-support/contact-support.component';
import {RoutingService} from 'src/app/services/routing.service';
import {MenuItem} from 'src/app/types/menu-item.enum';
import {PopupService} from 'src/app/services/popup.service';
import {HealthCheckService} from '../../services/health-check.service';
import {MessageService} from '../../services/message.service';
import {HealthStatus} from '../../types/health-status';
import {MenuItemStatus} from '../../types/menu-item-status.enum';
import {NgbModal} from '@ng-bootstrap/ng-bootstrap';
import {Constants} from '../../common/constants';
import {NavigationTarget} from 'src/app/types/navigation-target';
import {MessageComposeService} from '../../services/message-compose.service';
import {ServerEventService} from '../../services/server-event.service';
import {PopupNotificationAction} from '../../types/popup-notification-action';
import {LanguageService} from '../../services/language.service';
import {JobService} from '../../services/job.service';
import {Router} from '@angular/router';

@Component({
    selector: 'app-index',
    templateUrl: './index.component.html',
    styleUrls: ['./index.component.less'],
    changeDetection: ChangeDetectionStrategy.Eager,
    standalone: false
})
export class IndexComponent implements OnInit, OnDestroy {

  version?: string
  private readonly i18n = inject(I18nService)
  pageTitle = ''
  logoutInProgress = false
  MenuItem = MenuItem
  loginSubscription?: Subscription
  userLoadSubscription?: Subscription
  logoutSubscription?: Subscription
  logoutCompleteSubscription?: Subscription
  bannerSubscription?: Subscription
  preparingForShutdownSubscription?: Subscription
  closedNotificationsSubscription?: Subscription
  newMessageSubscription?: Subscription
  messagesRevokedSubscription?: Subscription
  userPassedLogin = false
  prepareForShutdownNotificationId: string|null = null

  constructor(
    public readonly dataService: DataService,
    private readonly userGuideService: UserGuideService,
    private readonly htmlService: HtmlService,
    private readonly customContentService: CustomContentService,
    private readonly authProviderService: AuthProviderService,
    private readonly modalService: NgbModal,
    public readonly routingService: RoutingService,
    private readonly popupService: PopupService,
    private readonly healthCheckService: HealthCheckService,
    private readonly messageService: MessageService,
    private readonly messageComposeService: MessageComposeService,
    private readonly serverEventService: ServerEventService,    private readonly languageService: LanguageService,
    // Injected so that background jobs tracked by the tab are followed up from any page (e.g. after a reload).
    private readonly jobService: JobService,
    private readonly router: Router
  ) {}

  ngOnInit(): void {
    this.logoutInProgress = false
    this.showUnsupportedLanguageNotice()
    this.bannerSubscription = this.dataService.onBannerChange$.subscribe((newBanner) => {
      setTimeout(() => {
        this.pageTitle = newBanner
      }, 1)
    })
    this.version = this.dataService.configuration.versionNumber
    this.logoutSubscription = this.authProviderService.onLogout$.subscribe(() => {
      this.logoutInProgress = true
      this.messageComposeService.clearDraft()
    })
    this.logoutCompleteSubscription = this.authProviderService.onLogoutComplete$.subscribe(() => {
      this.logoutInProgress = false
    })
    this.loginSubscription = this.authProviderService.afterLogin$.subscribe(() => {
      this.userPassedLogin = true
    })
    this.userLoadSubscription = this.dataService.onUserLoaded$.subscribe(() => {
      this.handlePostUserLoad()
    })
    this.preparingForShutdownSubscription = this.dataService.onPreparingForShutdown$.subscribe(() => {
      this.handlePrepareForShutdown()
    })
    this.messagesRevokedSubscription = this.dataService.onInternalMessagesRevoked$.subscribe(() => {
      this.handleInternalMessagesRevoked()
    })
    this.newMessageSubscription = this.serverEventService.newMessage$.subscribe((message) => {
      this.handleNewMessage(message.id, message.subject)
    })
    this.closedNotificationsSubscription = this.popupService.closedNotifications$.subscribe((notificationId) => {
      if (notificationId != null && this.prepareForShutdownNotificationId != null && notificationId === this.prepareForShutdownNotificationId) {
        // Needed so that if we trigger an error elsewhere that requires the notification to be displayed, we will not ignore it.
        this.prepareForShutdownNotificationId = null
      }
      if (notificationId != null && this.dataService.unreadMessagesNotificationId != null && notificationId === this.dataService.unreadMessagesNotificationId) {
        // Manually dismissed before the user got to "My messages" - MessagesComponent's own close
        // call is a safe no-op afterwards, but this keeps the stashed id from lingering regardless.
        this.dataService.unreadMessagesNotificationId = null
      }
      if (notificationId != null && this.dataService.healthNotificationId != null && notificationId === this.dataService.healthNotificationId) {
        this.dataService.healthNotificationId = null
      }
    })
    if (sessionStorage) {
      window.addEventListener("beforeunload", () => {
        sessionStorage.setItem("menuItemStatusMap", JSON.stringify(Array.from(this.dataService.getMenuItemStatusMap())))
      })
    }
  }

  ngOnDestroy(): void {
    if (this.loginSubscription) this.loginSubscription.unsubscribe()
    if (this.userLoadSubscription) this.userLoadSubscription.unsubscribe()
    if (this.logoutSubscription) this.logoutSubscription.unsubscribe()
    if (this.bannerSubscription) this.bannerSubscription.unsubscribe()
    if (this.preparingForShutdownSubscription) this.preparingForShutdownSubscription.unsubscribe()
    if (this.closedNotificationsSubscription) this.closedNotificationsSubscription.unsubscribe()
    if (this.newMessageSubscription) this.newMessageSubscription.unsubscribe()
    if (this.messagesRevokedSubscription) this.messagesRevokedSubscription.unsubscribe()
  }

  /** The community's administrator disabled internal messages for the current (organisation) user. */
  private handleInternalMessagesRevoked(): void {
    if (this.dataService.unreadMessagesNotificationId != null) {
      this.popupService.close(this.dataService.unreadMessagesNotificationId)
      this.dataService.unreadMessagesNotificationId = null
    }
    this.dataService.updateMenuItemStatus(MenuItem.myMessages, MenuItemStatus.None)
    const draftDiscarded = this.messageComposeService.discardImmediately()
    const onMessagesPage = this.router.url.startsWith('/settings/messages')
    if (onMessagesPage) {
      this.routingService.toHome()
    }
    if (draftDiscarded || onMessagesPage) {
      this.popupService.info(this.i18n.t('app.internalMessagesUnavailable'), true)
    }
  }

  private handleNewMessage(messageId: number, subject?: string): void {
    // My messages is unavailable to the demo account and, depending on their community, to organisation users (see handlePostUserLoad).
    if (!this.dataService.internalMessagesAvailable()) return
    const title = this.i18n.t('app.newMessageReceived')
    const subtitle = subject?.length ? subject : undefined
    const action = this.messagesNotificationAction(messageId)
    // A message notification that is still displayed is replaced rather than adding another notification.
    const existingId = this.dataService.unreadMessagesNotificationId
    if (existingId == null || !this.popupService.update(existingId, { message: title, subtitle: subtitle, action: action })) {
      this.dataService.unreadMessagesNotificationId = this.popupService.infoWithSubtitle(title, subtitle, true, action)
    }
    // The badge is raised before "My messages" is notified: if it is displaying the received messages it refreshes
    // them, which clears the badge (see MessagesComponent.load).
    this.dataService.updateMenuItemStatus(MenuItem.myMessages, MenuItemStatus.Info)
    this.messageService.notifyNewMessage()
  }


  private messagesNotificationAction(messageId?: number): PopupNotificationAction {
    return {
      target: this.routingService.linkToMyMessages(),
      handler: () => {
        this.closeModalsForNavigation()
        // Navigating to the page already displayed does nothing, so this is also needed for it to react.
        this.messageService.requestReceivedMessageDisplay(messageId)
      }
    }
  }

  private healthNotificationAction(): PopupNotificationAction {
    return {
      target: this.routingService.linkToServiceHealthDashboard(),
      handler: () => {
        this.closeModalsForNavigation()
        // Navigating to the page already displayed does nothing, so this is also needed for it to react.
        this.healthCheckService.requestRefresh()
      }
    }
  }

  /** Used when a notification is clicked to navigate elsewhere, so that no modal remains over the target screen. */
  private closeModalsForNavigation() {
    // A message draft is minimised first (simply dismissing it would leave it without a way to resume it).
    this.messageComposeService.minimise()
    this.modalService.dismissAll()
  }

  private handlePostLoginHealthStatus(health: HealthStatus) {
    if (health == HealthStatus.ERROR || health == HealthStatus.WARNING) {
      const isError = health == HealthStatus.ERROR
      this.dataService.updateMenuItemStatus(MenuItem.serviceHealthDashboard, isError ? MenuItemStatus.Error : MenuItemStatus.Warning)
      const action = this.healthNotificationAction()
      this.dataService.healthNotificationId = isError
        ? this.popupService.error(this.i18n.t('app.serviceHealthErrors.html'), true, action)
        : this.popupService.warning(this.i18n.t('app.serviceHealthWarnings.html'), true, action)
      // Done after the badge is raised: a displayed dashboard refreshes its checks, the result of which sets the badge.
      this.healthCheckService.requestRefresh()
    } else {
      this.dataService.updateMenuItemStatus(MenuItem.serviceHealthDashboard, MenuItemStatus.None)
    }
  }

  /**
   * Inform the user (once, in the language they had selected) that the language they had selected is not supported by
   * their community, and that the community's default language is being used instead.
   */
  private showUnsupportedLanguageNotice() {
    const notice = this.languageService.takeUnsupportedLanguageNotice()
    if (notice != undefined) {
      // Presented as plain text (the language name is defined by administrators).
      setTimeout(() => this.popupService.infoWithSubtitle(notice, undefined, true))
    }
    // The outcome of an operation that changed the language (the key is translated in the language now in use).
    const pendingKey = this.languageService.takePendingNotification()
    if (pendingKey != undefined) {
      setTimeout(() => this.popupService.success(this.i18n.t(pendingKey)))
    }
  }

  handlePostUserLoad(): void {
    // Lifted out of the (former) isSystemAdmin-only guard - the menuItemStatusMap is written for every
    // user by the beforeunload handler in ngOnInit (it now also carries the unread-messages badge, not
    // just the Test Bed admin's service-health badge), so every user needs to restore it on a refresh.
    let statusLoaded = false
    if (sessionStorage) {
      if (!this.userPassedLogin) {
        // This is a refresh
        const serialisedStatusMap = sessionStorage.getItem("menuItemStatusMap")
        if (serialisedStatusMap) {
          const statusMap = new Map<MenuItem, MenuItemStatus>(JSON.parse(serialisedStatusMap))
          statusMap.forEach((value, key) => {
            this.dataService.updateMenuItemStatus(key, value)
          })
          statusLoaded = true
        }
      }
      sessionStorage.removeItem("menuItemStatusMap")
    }
    if (!statusLoaded) {
      // Both checks are only ever run once, right after a genuine login (not a refresh - see
      // statusLoaded above), and run in parallel rather than one after the other since they are
      // independent. Order between the two resulting popups still matters though: .notifications-
      // container is a bottom-anchored column-reverse flex container, so whichever popup is raised
      // first ends up lowest - the health popup is raised first so the unread-messages popup (if any)
      // sits above it, as specified.
      const health$: Observable<HealthStatus|undefined> = this.dataService.isSystemAdmin ? this.healthCheckService.runPostLoginChecks() : of(undefined)
      // My messages is unavailable to the demo account and to organisation users of communities that don't allow
      // internal messages (see AuthorizationManager.canViewOwnMessages) - skip the call entirely rather than have it
      // fail server-side. The community's permission is only known once the community has been loaded.
      const unread$: Observable<{ unread: boolean }> = this.waitForCommunity().pipe(
        switchMap(() => {
          if (this.dataService.internalMessagesAvailable()) {
            return this.messageService.hasUnreadMessages()
          }
          // A stored draft can't be sent if messaging was disabled while the application was not loaded.
          this.messageComposeService.discardImmediately()
          return of({ unread: false })
        })
      )
      forkJoin([health$, unread$]).subscribe(([health, unread]) => {
        if (health != undefined) {
          this.handlePostLoginHealthStatus(health)
        }
        if (unread.unread) {
          this.dataService.updateMenuItemStatus(MenuItem.myMessages, MenuItemStatus.Info)
          // Stashed on DataService (not a local field, unlike prepareForShutdownNotificationId above)
          // so MessagesComponent can close this specific popup - not just clear the badge - when the
          // user visits "My messages".
          this.dataService.unreadMessagesNotificationId = this.popupService.info(this.i18n.t('app.unreadMessages'), true, this.messagesNotificationAction())
        }
      })
    }
    this.handlePrepareForShutdown()
  }

  private waitForCommunity(): Observable<void> {
    if (this.dataService.community != undefined) {
      return of(void 0)
    } else {
      return this.dataService.onCommunityLoaded$.pipe(
        filter(() => this.dataService.community != undefined),
        take(1)
      )
    }
  }

  handlePrepareForShutdown(): void {
    if (this.dataService.configuration.preparingForShutdown) {
      if (this.prepareForShutdownNotificationId == null) {
        this.prepareForShutdownNotificationId = this.popupService.warning(this.i18n.t('app.preparingForShutdown'), true)
      }
    } else {
      if (this.prepareForShutdownNotificationId != null) {
        this.popupService.close(this.prepareForShutdownNotificationId)
        this.prepareForShutdownNotificationId = null
      }
    }
  }

  showRestApi(): boolean {
    return this.dataService.configuration && this.dataService.configuration.automationApiEnabled
  }

  showContactUs(): boolean {
    return this.dataService.configuration && this.dataService.configuration.emailEnabled && this.dataService.configuration.emailContactFormEnabled
  }

  showMoreInfo(): boolean {
    return this.dataService.configuration && this.dataService.configuration.moreInfoEnabled
  }

  showReleaseInfo(): boolean {
    return this.dataService.configuration && this.dataService.configuration.releaseInfoEnabled
  }

  contactUs() {
    this.modalService.open(ContactSupportComponent, { size: 'lg' })
  }

  showProvideFeedback(): boolean {
		return !this.showContactUs() && (this.dataService.configuration && this.dataService.configuration.surveyEnabled)
  }

  provideFeedbackLink(): string {
    return this.dataService.configuration.surveyAddress
  }

  moreInfoLink(): string {
    return this.dataService.configuration.moreInfoAddress
  }

  releaseInfoLink(): string {
    return this.dataService.configuration.releaseInfoAddress
  }

  userGuideLink() {
		let link = this.userGuideService.userGuideLink()
		window.open(link, '_blank')
  }

  showUserGuide():boolean {
		return this.dataService.configuration != undefined
  }

  showLegalNotice():boolean {
		let vendor = this.dataService.vendor
		if (vendor != undefined && (vendor.legalNotices || vendor.communityLegalNoticeAppliesAndExists)) {
      return true
    } else {
      return this.dataService.configuration?.hasDefaultLegalNotice
    }
  }

  onLegalNotice() {
		let vendor = this.dataService.vendor
		if (vendor != undefined && vendor.legalNotices) {
			this.doShowLegalNotice(vendor.legalNotices.content!)
    } else {
      let response: Observable<any>
			if (vendor) {
				let communityId = vendor.community
				response = this.customContentService.getCommunityDefaultCustomContent(Constants.CUSTOM_CONTENT_TYPE.LEGAL_NOTICE, communityId)
      } else {
        response = this.customContentService.getTestBedDefaultLegalNotice()
      }
      response.subscribe((data) => {
				if (data.exists == true) {
          this.doShowLegalNotice(data.content)
        }
      })
    }
  }

  doShowLegalNotice(html: string): void {
    this.htmlService.showHtml(this.i18n.t('app.legalNoticeTitle'), html)
  }

  isAuthenticated(): boolean {
    return this.authProviderService.isAuthenticated()
  }

  toggleMenu() {
    this.dataService.setMenuVisibility(!this.dataService.menuVisibility)
  }

  copyExternalLink() {
    this.dataService.copyExternalLink().subscribe((value) => {
      if (value) {
        this.popupService.success(this.i18n.t('app.linkCopied'))
      }
    })
  }

  /**
   * Bound directly in the template (evaluated on every change detection cycle, unlike the previous
   * click handler), so - unlike the imperative toX() methods this mirrors - this must tolerate
   * dataService.community being momentarily undefined (e.g. before it's resolved) rather than
   * relying on a non-null assertion, to avoid breaking rendering of the whole left-hand menu.
   */
  domainManagementTarget(): NavigationTarget {
    const domainId = this.dataService.community?.domainId
    if (this.dataService.isSystemAdmin || domainId == undefined) {
      return this.routingService.linkToDomains()
    } else {
      return this.routingService.linkToDomain(domainId)
    }
  }

  communityManagementTarget(): NavigationTarget {
    if (this.dataService.isSystemAdmin) {
      return this.routingService.linkToUserManagement()
    } else {
      return this.routingService.linkToCommunity(this.dataService.community?.id ?? -1)
    }
  }

  protected readonly Constants = Constants;
}
