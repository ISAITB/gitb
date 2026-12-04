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

import {Injectable} from '@angular/core';
import {HttpResponse} from '@angular/common/http';
import {NavigationStart, Router} from '@angular/router';
import {EMPTY, Observable, Subscriber} from 'rxjs';
import {filter, map} from 'rxjs/operators';
import {saveAs} from 'file-saver';
import {ROUTES} from '../common/global';
import {Constants} from '../common/constants';
import {Utils} from '../common/utils';
import {UserJobUpdate} from '../types/user-job-update';
import {JobReference} from '../types/job-reference';
import {HttpRequestConfig} from '../types/http-request-config.type';
import {RestService} from './rest.service';
import {ServerEventService} from './server-event.service';
import {PopupService} from './popup.service';
import {ErrorService} from './error.service';
import {I18nService} from './i18n.service';
import {AuthProviderService} from './auth-provider.service';

/**
 * The kind of result of a background job: a file to download, a JSON document, or nothing.
 */
export type JobResultType = 'file' | 'json' | 'empty'

export interface JobOptions {

  type: JobResultType
  /** Message key of the notification shown if the user leaves the page while the job is pending. */
  leaveKey?: string
  /** Message key of the notification shown if the job completes after the user left the page. */
  doneKey?: string
  /** Message key of the notification shown if the job fails after the user left the page (clicking it displays the error). */
  failedKey?: string
  /** Cancel the job if the user leaves the page (for results that only make sense on the page that requested them). */
  discardOnLeave?: boolean
  /** The name of the downloaded file if the server provides none (file results). */
  fallbackFileName?: string
  /** Return only the response's body to the caller (file results), instead of the full HTTP response. */
  bodyOnly?: boolean

}

interface TrackedJob extends JobOptions {

  id: string

}

/**
 * A job whose start request is in progress (its identifier is not yet known).
 */
interface PendingStart {

  options: JobOptions
  subscriber: Subscriber<any>
  detached: boolean

}

/**
 * Runs the operations that the server executes as background jobs (e.g. report generation, data exports).
 *
 * The request starting a job returns the job's identifier. The job's completion is signalled through the server event
 * channel, after which the result is retrieved (once). As long as the user stays on the page, this is transparent to the
 * caller, which receives the result as if from a regular request. If the user leaves the page, the caller's observable
 * completes without a result and the user is notified when the job completes (with the option to download its file).
 *
 * Jobs are tracked per browser tab (in the session storage), so that they survive a page reload.
 */
@Injectable({
  providedIn: 'root'
})
export class JobService {

  /** Data exports (only the produced archive's content is returned). */
  public static readonly DATA_EXPORT_JOB: JobOptions = {
    type: 'file',
    leaveKey: 'jobs.pending.export',
    doneKey: 'jobs.ready.export',
    failedKey: 'jobs.failed.export',
    fallbackFileName: 'export.zip', // i18n-ignore
    bodyOnly: true
  }

  /** Archives of files (only the produced archive's content is returned). */
  public static readonly ARCHIVE_JOB: JobOptions = {
    type: 'file',
    leaveKey: 'jobs.pending.archive',
    doneKey: 'jobs.ready.archive',
    failedKey: 'jobs.failed.archive',
    fallbackFileName: 'archive.zip', // i18n-ignore
    bodyOnly: true
  }

  /** Import previews (only meaningful on the page showing them). */
  public static readonly IMPORT_PREVIEW_JOB: JobOptions = {
    type: 'json',
    discardOnLeave: true
  }

  /** Import completions. */
  public static readonly IMPORT_JOB: JobOptions = {
    type: 'empty',
    leaveKey: 'jobs.pending.import',
    doneKey: 'jobs.completed.import',
    failedKey: 'jobs.failed.import'
  }

  /** Administrative operations that may take long (e.g. deletions) with no result. */
  public static readonly ADMIN_ACTION_JOB: JobOptions = {
    type: 'empty',
    leaveKey: 'jobs.pending.action',
    doneKey: 'jobs.completed.action',
    failedKey: 'jobs.failed.action'
  }

  /** Administrative operations that may take long (e.g. merges), returning a JSON result. */
  public static readonly ADMIN_ACTION_JSON_JOB: JobOptions = {
    type: 'json',
    leaveKey: 'jobs.pending.action',
    doneKey: 'jobs.completed.action',
    failedKey: 'jobs.failed.action'
  }

  private static readonly STORAGE_KEY = 'itb-jobs'
  private static readonly RECENT_UPDATES_LIMIT = 50

  // The jobs of this tab.
  private readonly jobs = new Map<string, TrackedJob>()
  // The callers awaiting the results of jobs (jobs without a caller are detached from the page that started them).
  private readonly subscribers = new Map<string, Subscriber<any>>()
  private readonly pendingStarts = new Set<PendingStart>()
  // Updates of jobs not (yet) tracked, as a job may complete before the response announcing it is received.
  private readonly recentUpdates = new Map<string, number>()

  constructor(
    private readonly restService: RestService,
    private readonly serverEventService: ServerEventService,
    private readonly popupService: PopupService,
    private readonly errorService: ErrorService,
    private readonly i18n: I18nService,
    private readonly router: Router,
    authProviderService: AuthProviderService
  ) {
    this.load()
    this.serverEventService.jobUpdate$.subscribe((update) => this.onUpdate(update))
    // Catch up on updates that may have been missed while there was no channel (including after a page reload).
    this.serverEventService.channelId$.pipe(filter((channelId) => channelId != undefined)).subscribe(() => this.checkJobs())
    this.router.events.pipe(filter((event) => event instanceof NavigationStart)).subscribe((event) => this.onNavigation((event as NavigationStart).url))
    authProviderService.onLogout$.subscribe(() => this.clear())
  }

  /**
   * Run a background job.
   *
   * @param start$ The request starting the job (returning the job's identifier).
   * @param options The job's options.
   * @return The job's result: the HTTP response for file results, the parsed document for JSON results. Completes
   * without a result if the user leaves the page before the job completes.
   */
  run<T>(start$: Observable<JobReference>, options: JobOptions): Observable<T> {
    return new Observable<T>((subscriber) => {
      const start: PendingStart = {options: options, subscriber: subscriber, detached: false}
      this.pendingStarts.add(start)
      let started = false
      const subscription = start$.subscribe({
        next: (reference) => {
          this.pendingStarts.delete(start)
          if (reference?.jobId != undefined) {
            started = true
            const job: TrackedJob = {...start.options, id: reference.jobId}
            if (start.detached && job.discardOnLeave) {
              this.cancel(job.id)
            } else {
              this.jobs.set(job.id, job)
              if (!start.detached) {
                this.subscribers.set(job.id, subscriber)
              }
              this.save()
              const status = this.recentUpdates.get(job.id)
              if (status != undefined) {
                this.recentUpdates.delete(job.id)
                this.onFinished(job, status)
              }
            }
          }
        },
        error: (error) => {
          this.pendingStarts.delete(start)
          subscriber.error(error)
        },
        complete: () => {
          this.pendingStarts.delete(start)
          if (!started) subscriber.complete()
        }
      })
      return () => {
        // A start detached by leaving the page must still complete (the job may already exist).
        if (!start.detached) {
          this.pendingStarts.delete(start)
          subscription.unsubscribe()
        }
      }
    })
  }

  /**
   * Run a background job started with a GET request (see run). Response handling options of the request
   * (binary/text responses) do not apply to the start request (it returns the job's identifier).
   */
  getJob<T>(config: HttpRequestConfig, options: JobOptions): Observable<T> {
    return this.run<T>(this.restService.get<JobReference>(this.startConfig(config)), options)
  }

  /**
   * Run a background job started with a POST request (see getJob).
   */
  postJob<T>(config: HttpRequestConfig, options: JobOptions): Observable<T> {
    return this.run<T>(this.restService.post<JobReference>(this.startConfig(config)), options)
  }

  /**
   * Run a background job started with a DELETE request (see getJob).
   */
  deleteJob<T>(config: HttpRequestConfig, options: JobOptions): Observable<T> {
    return this.run<T>(this.restService.delete<JobReference>(this.startConfig(config)), options)
  }

  /**
   * Make a search request for which the backend returns all results as a CSV export (instead of JSON), produced as a
   * background job, and save the resulting file.
   */
  exportCsv(path: string, data: any): Observable<void> {
    return this.postJob<HttpResponse<ArrayBuffer>>({
      path: path,
      authenticate: true,
      data: data,
      accept: 'text/csv' // i18n-ignore
    }, {
      type: 'file',
      leaveKey: 'jobs.pending.export',
      doneKey: 'jobs.ready.export',
      failedKey: 'jobs.failed.export',
      fallbackFileName: 'export.csv' // i18n-ignore
    }).pipe(
      map((response) => {
        if (response) {
          saveAs(new Blob([response.body as ArrayBuffer], {type: 'text/csv'}), Utils.fileNameFromContentDisposition(response, 'export.csv')) // i18n-ignore
        }
      })
    )
  }

  private startConfig(config: HttpRequestConfig): HttpRequestConfig {
    const {arrayBuffer, text, httpResponse, ...startConfig} = config
    return startConfig
  }

  private onUpdate(update: UserJobUpdate) {
    if (this.isFinished(update.status)) {
      const job = this.jobs.get(update.id)
      if (job) {
        this.onFinished(job, update.status)
      } else {
        this.recentUpdates.set(update.id, update.status)
        if (this.recentUpdates.size > JobService.RECENT_UPDATES_LIMIT) {
          this.recentUpdates.delete(this.recentUpdates.keys().next().value!)
        }
      }
    }
  }

  private onFinished(job: TrackedJob, status: number) {
    this.jobs.delete(job.id)
    this.save()
    const subscriber = this.subscribers.get(job.id)
    this.subscribers.delete(job.id)
    if (subscriber && !subscriber.closed) {
      this.fetchResult<any>(job).subscribe({
        next: (result) => {
          subscriber.next(job.type == 'file' && job.bodyOnly ? result?.body : result)
          subscriber.complete()
        },
        error: (error) => subscriber.error(error),
        complete: () => subscriber.complete()
      })
    } else {
      this.notifyDetached(job, status)
    }
  }

  /**
   * Notify the user of the outcome of a job whose page was left.
   */
  private notifyDetached(job: TrackedJob, status: number) {
    if (status == Constants.USER_JOB_STATUS.FAILED) {
      // Retrieving the result displays the error.
      this.popupService.error(this.i18n.t(job.failedKey ?? 'jobs.failed'), true, {
        handler: () => this.fetchResult(job, this.expiredHandler()).subscribe()
      })
    } else if (job.type == 'file') {
      this.popupService.success(this.i18n.t(job.doneKey ?? 'jobs.ready.file'), true, {
        handler: () => this.download(job)
      })
    } else {
      if (job.doneKey) {
        this.popupService.success(this.i18n.t(job.doneKey))
      }
      // The result is not needed.
      this.cancel(job.id)
    }
  }

  private download(job: TrackedJob) {
    this.fetchResult<HttpResponse<ArrayBuffer>>(job, this.expiredHandler()).subscribe((response) => {
      if (response) {
        const contentType = response.headers.get('Content-Type') ?? 'application/octet-stream' // i18n-ignore
        saveAs(new Blob([response.body as ArrayBuffer], {type: contentType}), Utils.fileNameFromContentDisposition(response, job.fallbackFileName ?? 'download'))
      }
    })
  }

  /**
   * Error handling for results retrieved after the page was left, for which the result may have expired.
   */
  private expiredHandler(): (error: any) => Observable<any> {
    return (error: any) => {
      if (error?.status == 404) {
        this.popupService.warning(this.i18n.t('jobs.expired'))
        return EMPTY
      } else {
        // The error is fully handled here (there is no caller to propagate it to).
        this.errorService.showErrorMessage(error)
        return EMPTY
      }
    }
  }

  private fetchResult<T>(job: TrackedJob, errorHandler?: (error: any) => Observable<any>): Observable<T> {
    const path = ROUTES.controllers.UserJobService.getJobResult(job.id).url
    if (job.type == 'file') {
      return this.restService.get<T>({
        path: path,
        authenticate: true,
        arrayBuffer: true,
        httpResponse: true,
        errorHandler: errorHandler
      })
    } else {
      return this.restService.get<T>({
        path: path,
        authenticate: true,
        errorHandler: errorHandler
      })
    }
  }

  private cancel(jobId: string) {
    this.restService.delete<void>({
      path: ROUTES.controllers.UserJobService.cancelJob(jobId).url,
      authenticate: true,
      errorHandler: () => EMPTY
    }).subscribe()
  }

  /**
   * Leaving the page detaches its pending jobs (or cancels them if their result is only meaningful on the page).
   */
  private onNavigation(url: string) {
    if ((this.subscribers.size > 0 || this.pendingStarts.size > 0) && this.pathOf(url) != this.pathOf(this.router.url)) {
      const subscribers = [...this.subscribers.entries()]
      this.subscribers.clear()
      const leaveKeys = new Set<string>()
      // Jobs whose start request is still in progress.
      const starts = [...this.pendingStarts]
      this.pendingStarts.clear()
      starts.forEach((start) => {
        start.detached = true
        if (!start.options.discardOnLeave && start.options.leaveKey) {
          leaveKeys.add(start.options.leaveKey)
        }
        start.subscriber.complete()
      })
      subscribers.forEach(([jobId, subscriber]) => {
        const job = this.jobs.get(jobId)
        if (job?.discardOnLeave) {
          this.jobs.delete(jobId)
          this.cancel(jobId)
        } else if (job?.leaveKey) {
          leaveKeys.add(job.leaveKey)
        }
        subscriber.complete()
      })
      this.save()
      leaveKeys.forEach((key) => this.popupService.info(this.i18n.t(key)))
    }
  }

  /**
   * Check the status of the tracked jobs (e.g. after a page reload or the loss of the event channel).
   */
  private checkJobs() {
    if (this.jobs.size > 0) {
      this.restService.get<UserJobUpdate[]>({
        path: ROUTES.controllers.UserJobService.getJobs().url,
        params: {
          ids: [...this.jobs.keys()].join(',')
        },
        authenticate: true,
        errorHandler: () => EMPTY
      }).subscribe((updates) => {
        const statuses = new Map<string, number>()
        updates?.forEach((update) => statuses.set(update.id, update.status))
        ;[...this.jobs.values()].forEach((job) => {
          const status = statuses.get(job.id)
          if (status == undefined) {
            // The job no longer exists (e.g. it was cancelled or its result expired).
            this.jobs.delete(job.id)
            const subscriber = this.subscribers.get(job.id)
            this.subscribers.delete(job.id)
            subscriber?.complete()
          } else if (this.isFinished(status)) {
            this.onFinished(job, status)
          }
        })
        this.save()
      })
    }
  }

  private clear() {
    // Jobs still being started are discarded once their identifier is known.
    const starts = [...this.pendingStarts]
    this.pendingStarts.clear()
    starts.forEach((start) => {
      start.detached = true
      start.options = {...start.options, discardOnLeave: true}
      start.subscriber.complete()
    })
    const subscribers = [...this.subscribers.values()]
    this.subscribers.clear()
    this.jobs.clear()
    this.recentUpdates.clear()
    this.save()
    subscribers.forEach((subscriber) => subscriber.complete())
  }

  private isFinished(status: number) {
    return status == Constants.USER_JOB_STATUS.COMPLETED || status == Constants.USER_JOB_STATUS.FAILED
  }

  private pathOf(url: string) {
    return url.split(/[?#]/)[0]
  }

  private load() {
    try {
      const stored = sessionStorage.getItem(JobService.STORAGE_KEY)
      if (stored) {
        (JSON.parse(stored) as TrackedJob[]).forEach((job) => this.jobs.set(job.id, job))
      }
    } catch (e) {
      // Session storage not available or invalid content - nothing to restore.
    }
  }

  private save() {
    try {
      if (this.jobs.size == 0) {
        sessionStorage.removeItem(JobService.STORAGE_KEY)
      } else {
        sessionStorage.setItem(JobService.STORAGE_KEY, JSON.stringify([...this.jobs.values()]))
      }
    } catch (e) {
      // Session storage not available - jobs are tracked in memory only.
    }
  }

}
