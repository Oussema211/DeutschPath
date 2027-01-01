import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { Router } from '@angular/router';
import { StudyTimer } from './study-timer';

const URL = '/api/student/study-time';
const time = (todaySeconds: number) => ({ todaySeconds, goalMinutes: 20, weekSeconds: 0, totalSeconds: 0, week: [] });

describe('StudyTimer', () => {
  let http: HttpTestingController;
  let timer: StudyTimer;
  const router = { url: '/app/lessons/1' };

  beforeEach(() => {
    vi.useFakeTimers();
    router.url = '/app/lessons/1';
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting(), { provide: Router, useValue: router }],
    });
    http = TestBed.inject(HttpTestingController);
    timer = TestBed.inject(StudyTimer);
    timer.start();
    http.expectOne({ method: 'GET', url: URL }).flush(time(0));
  });
  afterEach(() => {
    timer.stop();
    http.verify();
    vi.useRealTimers();
  });

  it('reports active time in slices and publishes the server total', () => {
    vi.advanceTimersByTime(30_000);
    const req = http.expectOne({ method: 'POST', url: URL });
    expect(req.request.body).toEqual({ seconds: 30 });
    req.flush(time(30));
    expect(timer.time()?.todaySeconds).toBe(30);
  });

  it('does not count pages that are not for studying', () => {
    router.url = '/app/profile';
    vi.advanceTimersByTime(60_000);
    http.expectNone({ method: 'POST', url: URL });
  });

  it('stops during a break, but keeps counting during a voice call', () => {
    let total = 0;
    const run = (ms: number) => {
      for (let t = 0; t < ms; t += 5_000) {
        vi.advanceTimersByTime(5_000);
        for (const r of http.match({ method: 'POST', url: URL })) {
          total += r.request.body.seconds;
          r.flush(time(total));
        }
      }
    };
    run(10 * 60_000);
    expect(total).toBeGreaterThan(80);
    expect(total).toBeLessThanOrEqual(120);
    const before = total;
    timer.inCall.set(true);
    run(5 * 60_000);
    expect(total - before).toBeGreaterThanOrEqual(270);
  });

  it('keeps a failed slice for the next report', () => {
    vi.advanceTimersByTime(30_000);
    http.expectOne({ method: 'POST', url: URL }).flush(null, { status: 503, statusText: 'x' });
    vi.advanceTimersByTime(5_000);
    expect(http.expectOne({ method: 'POST', url: URL }).request.body).toEqual({ seconds: 35 });
  });
});
