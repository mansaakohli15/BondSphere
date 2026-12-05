const $ = (sel) => document.querySelector(sel);
const $$ = (sel) => Array.from(document.querySelectorAll(sel));

function showStatus(msg, isOk = false) {
    const box = $('#status-banner');
    if (!msg) {
        box.classList.add('hidden');
        box.classList.remove('alert-ok');
        box.textContent = '';
        return;
    }
    box.textContent = msg;
    box.classList.toggle('alert-ok', isOk);
    box.classList.remove('hidden');
}

async function withBusy(btn, labelWhileBusy, fn) {
    const orig = btn.textContent;
    btn.disabled = true;
    btn.textContent = labelWhileBusy;
    try {
        return await fn();
    } finally {
        btn.disabled = false;
        btn.textContent = orig;
    }
}

async function api(url, options) {
    showStatus('');
    const res = await fetch(url, {
        headers: { 'Content-Type': 'application/json' },
        ...options
    });
    const body = await res.json();
    if (!res.ok) {
        const detail = body.details && body.details.length
            ? ' — ' + body.details.map(d => `${d.field}: ${d.message}`).join('; ')
            : '';
        throw new Error(`${body.code || res.status}: ${body.message || 'Request failed'}${detail}`);
    }
    return body;
}

function formPayload(form) {
    const data = {};
    new FormData(form).forEach((v, k) => { data[k] = v; });
    return data;
}

function fmt(n, digits = 6) {
    if (n === null || n === undefined) return '—';
    return Number(n).toLocaleString(undefined, {
        minimumFractionDigits: Math.min(digits, 4),
        maximumFractionDigits: digits
    });
}

function gridAndYAxis(padX, padY, w, h, minY, maxY, yDigits = 2) {
    const midY = (minY + maxY) / 2;
    return [minY, midY, maxY].map(v => {
        const y = padY + h - ((v - minY) / (maxY - minY || 1)) * h;
        return `<line x1="${padX}" y1="${y.toFixed(1)}" x2="${padX + w}" y2="${y.toFixed(1)}" stroke="#e6ecf4" stroke-dasharray="2 3"/>
                <text x="${padX - 7}" y="${(y + 3).toFixed(1)}" font-size="9.5" font-family="ui-monospace, Consolas, monospace" text-anchor="end" fill="#64748b">${v.toFixed(yDigits)}</text>`;
    }).join('');
}

// Navigation tabs
$$('.tab').forEach(btn => {
    btn.addEventListener('click', () => {
        $$('.tab').forEach(b => b.classList.remove('active'));
        $$('.panel').forEach(p => p.classList.remove('active'));
        btn.classList.add('active');
        $(`#tab-${btn.dataset.tab}`).classList.add('active');
    });
});

// 1. Bond Pricer & Solver
async function runPrice() {
    try {
        const payload = formPayload($('#bond-form'));
        const res = await api('/api/v1/bonds/price', {
            method: 'POST', body: JSON.stringify(payload)
        });
        $('#kpi-clean').textContent = fmt(res.cleanPer100, 8);
        $('#kpi-accrued').textContent = fmt(res.accruedPer100, 8);
        $('#kpi-dirty').textContent = fmt(res.dirtyPer100, 8);
        $('#kpi-yield').textContent = (Number(payload.annualYield) * 100).toFixed(4) + '%';
        $('#kpi-moddur').textContent = fmt(res.modifiedDuration, 6);
        $('#kpi-cvx').textContent = fmt(res.convexity, 6);
        $('#kpi-dv01').textContent = fmt(res.dv01Per100, 6);
        $('#macdur-pill').textContent = `MacDur: ${fmt(res.macaulayDuration, 6)} yrs`;

        const badge = $('#audit-badge');
        badge.className = `badge ${res.invariantPassed ? 'badge-ok' : 'badge-warn'}`;
        badge.textContent = `Invariants: ${res.invariantPassed ? 'PASS' : 'FAIL'} (${res.invariantChecks} checks) · SHA256 ${res.inputHash.slice(0, 10)}…`;

        $('#notional-summary').textContent =
            `Holding Notional: Clean=${fmt(res.cleanAmount, 2)} · Accrued=${fmt(res.accruedAmount, 2)} · Dirty=${fmt(res.dirtyAmount, 2)} · DV01=${fmt(res.dv01Amount, 2)}`;
        $('#flow-count').textContent = `${res.cashFlows.length} remaining flow(s)`;

        const tbody = $('#flows-table tbody');
        tbody.innerHTML = res.cashFlows.map(r => `
            <tr>
                <td>${r.accrualStart}</td>
                <td>${r.accrualEnd}</td>
                <td>${r.paymentDate}</td>
                <td class="mono">${r.yearFraction}</td>
                <td class="num">${fmt(r.couponAmount, 4)}</td>
                <td class="num">${fmt(r.principalAmount, 2)}</td>
                <td class="num">${fmt(r.discountFactor, 8)}</td>
                <td class="num">${fmt(r.presentValuePer100, 6)}</td>
                <td class="num">${fmt(r.presentValue, 2)}</td>
            </tr>`).join('');

        drawShockChart(res.shockLadder, Number(res.cleanPer100));
        await refreshAudit();
    } catch (e) {
        showStatus(e.message);
    }
}

async function runSolveYield() {
    try {
        const payload = formPayload($('#bond-form'));
        const res = await api('/api/v1/bonds/solve-yield', {
            method: 'POST', body: JSON.stringify(payload)
        });
        $('#bond-form input[name="annualYield"]').value = res.solvedYield;
        $('#kpi-clean').textContent = fmt(res.repricedCleanPer100, 8);
        $('#kpi-accrued').textContent = fmt(res.accruedPer100, 8);
        $('#kpi-dirty').textContent = fmt(res.dirtyPer100, 8);
        $('#kpi-yield').textContent = (Number(res.solvedYield) * 100).toFixed(6) + '%';
        $('#kpi-moddur').textContent = fmt(res.modifiedDuration, 6);
        $('#kpi-cvx').textContent = fmt(res.convexity, 6);
        $('#kpi-dv01').textContent = fmt(res.dv01Per100, 6);

        const badge = $('#audit-badge');
        badge.className = 'badge badge-ok';
        badge.textContent = `Solved Yield=${(Number(res.solvedYield) * 100).toFixed(6)}% (${res.iterations} iters, ${res.bisectionSteps} bisections)`;
    } catch (e) {
        showStatus(e.message);
    }
}

function drawShockChart(shocks, baseClean) {
    const svg = $('#shock-chart');
    if (!shocks || !shocks.length) return;
    const pts = [
        ...shocks.map(s => ({
            x: Number(s.basisPoints),
            y: Number(s.shockedCleanPer100),
            est: baseClean + Number(s.durationEstimate)
        })),
        { x: 0, y: baseClean, est: baseClean }
    ].sort((a, b) => a.x - b.x);

    const allY = pts.flatMap(p => [p.y, p.est]);
    const padRange = Math.max(0.08, (Math.max(...allY) - Math.min(...allY)) * 0.12);
    const minY = Math.min(...allY) - padRange;
    const maxY = Math.max(...allY) + padRange;
    const padX = 58, padY = 26, w = 640 - padX - 24, h = 220 - padY - 26;
    const minX = Math.min(...pts.map(p => p.x)), maxX = Math.max(...pts.map(p => p.x));
    const sx = x => padX + ((x - minX) / (maxX - minX || 1)) * w;
    const sy = y => padY + h - ((y - minY) / (maxY - minY || 1)) * h;

    const polyActual = pts.map(p => `${sx(p.x).toFixed(1)},${sy(p.y).toFixed(1)}`).join(' ');
    const polyDur = pts.map(p => `${sx(p.x).toFixed(1)},${sy(p.est).toFixed(1)}`).join(' ');
    const basePt = pts.find(p => p.x === 0);

    svg.innerHTML = `
        <defs>
            <linearGradient id="shockGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stop-color="#163e7a" stop-opacity="0.14"/>
                <stop offset="100%" stop-color="#163e7a" stop-opacity="0.0"/>
            </linearGradient>
        </defs>
        ${gridAndYAxis(padX, padY, w, h, minY, maxY, 2)}
        <line x1="${padX}" y1="${padY + h}" x2="${padX + w}" y2="${padY + h}" stroke="#cbd5e1"/>
        <line x1="${padX}" y1="${padY}" x2="${padX}" y2="${padY + h}" stroke="#cbd5e1"/>
        ${basePt ? `<line x1="${sx(0).toFixed(1)}" y1="${padY}" x2="${sx(0).toFixed(1)}" y2="${padY + h}" stroke="#cbd5e1" stroke-dasharray="3 3"/>` : ''}
        <polygon fill="url(#shockGrad)" points="${sx(pts[0].x).toFixed(1)},${padY + h} ${polyActual} ${sx(pts[pts.length - 1].x).toFixed(1)},${padY + h}"/>
        <polyline fill="none" stroke="#64748b" stroke-dasharray="5 4" stroke-width="1.6" points="${polyDur}"/>
        <polyline fill="none" stroke="#163e7a" stroke-width="2.4" points="${polyActual}"/>
        ${pts.map(p => {
            const isBase = p.x === 0;
            return `<circle cx="${sx(p.x).toFixed(1)}" cy="${sy(p.y).toFixed(1)}" r="${isBase ? 4.8 : 3.8}" fill="${isBase ? '#0f766e' : '#163e7a'}" stroke="#ffffff" stroke-width="1.5">
                        <title>${p.x} bp: Clean=${p.y.toFixed(4)} (Dur Est=${p.est.toFixed(4)})</title>
                    </circle>
                    <text x="${sx(p.x).toFixed(1)}" y="${padY + h + 15}" font-size="9.5" font-family="ui-monospace, Consolas, monospace" text-anchor="middle" fill="${isBase ? '#0f172a' : '#64748b'}" font-weight="${isBase ? '600' : '400'}">${p.x > 0 ? '+' + p.x : p.x}bp</text>`;
        }).join('')}
        <g transform="translate(${padX + 10}, 10)">
            <line x1="0" y1="6" x2="14" y2="6" stroke="#163e7a" stroke-width="2.4"/>
            <text x="19" y="9" font-size="10" fill="#1e293b" font-weight="600">Full Reprice</text>
            <line x1="94" y1="6" x2="108" y2="6" stroke="#64748b" stroke-dasharray="4 3" stroke-width="1.6"/>
            <text x="113" y="9" font-size="10" fill="#64748b">1st-Order Duration Tangent</text>
        </g>`;
}

// 2. Curve & Key-Rate Risk
async function runCurvePrice() {
    try {
        const bond = formPayload($('#bond-form'));
        const curve = formPayload($('#curve-form'));
        const res = await api('/api/v1/curves/price', {
            method: 'POST', body: JSON.stringify({ ...bond, ...curve })
        });
        $('#c-clean').textContent = fmt(res.cleanPer100, 8);
        $('#c-dur').textContent = fmt(res.effectiveDuration, 6);
        $('#c-krdsum').textContent = fmt(res.keyRateDurationSum, 6);
        $('#c-dv01').textContent = fmt(res.curveDv01Per100, 6);
        $('#c-par').textContent = fmt(res.parallelShockChangePer100, 6);
        $('#c-twist').textContent = fmt(res.twistShockChangePer100, 6);
        if (res.solvedZSpreadBps !== null) {
            $('#curve-form input[name="spreadBps"]').value = res.solvedZSpreadBps;
        }
        $('#c-demand-note').textContent = res.demandQuantityChangePct !== null
            ? `Demand Linkage (${res.demandInstrumentId}): parallel rate shock implies ${res.demandQuantityChangePct.toFixed(2)}% quantity shift (synthetic OLS association).`
            : 'No bundled demand elasticity series for this Bond ID (DEMO-A and DEMO-B are bundled).';

        drawKrdChart(res.keyRates);
        $('#krd-table tbody').innerHTML = res.keyRates.map(r => `
            <tr>
                <td class="mono">${r.tenor}</td>
                <td>${r.date}</td>
                <td class="num">${fmt(r.zeroRatePct, 4)}%</td>
                <td class="num">${fmt(r.effectiveDuration, 6)}</td>
                <td class="num">${fmt(r.dv01Per100, 6)}</td>
            </tr>`).join('');
    } catch (e) {
        showStatus(e.message);
    }
}

function drawZeroCurve(snapshot) {
    const svg = $('#curve-chart');
    const pts = snapshot.curve.points.map((p, idx) => ({
        label: p.tenor ? `${p.tenor.count}${p.tenor.unit}` : p.date,
        rate: Number(p.zeroRate) * 100,
        idx
    }));
    const minY = Math.min(...pts.map(p => p.rate)) - 0.15;
    const maxY = Math.max(...pts.map(p => p.rate)) + 0.22;
    const padX = 52, padY = 22, w = 640 - padX - 24, h = 195 - padY - 26;
    const sx = i => padX + (i / (pts.length - 1 || 1)) * w;
    const sy = r => padY + h - ((r - minY) / (maxY - minY || 1)) * h;
    const line = pts.map(p => `${sx(p.idx).toFixed(1)},${sy(p.rate).toFixed(1)}`).join(' ');

    svg.innerHTML = `
        <defs>
            <linearGradient id="curveGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stop-color="#0f766e" stop-opacity="0.18"/>
                <stop offset="100%" stop-color="#0f766e" stop-opacity="0.01"/>
            </linearGradient>
        </defs>
        ${gridAndYAxis(padX, padY, w, h, minY, maxY, 2)}
        <line x1="${padX}" y1="${padY + h}" x2="${padX + w}" y2="${padY + h}" stroke="#cbd5e1"/>
        <line x1="${padX}" y1="${padY}" x2="${padX}" y2="${padY + h}" stroke="#cbd5e1"/>
        <polygon fill="url(#curveGrad)" points="${sx(0).toFixed(1)},${padY + h} ${line} ${sx(pts.length - 1).toFixed(1)},${padY + h}"/>
        <polyline fill="none" stroke="#0f766e" stroke-width="2.4" points="${line}"/>
        ${pts.map(p => `<circle cx="${sx(p.idx).toFixed(1)}" cy="${sy(p.rate).toFixed(1)}" r="3.8" fill="#0f766e" stroke="#ffffff" stroke-width="1.5">
                <title>${p.label}: ${p.rate.toFixed(4)}%</title>
            </circle>
            <text x="${sx(p.idx).toFixed(1)}" y="${padY + h + 15}" font-size="9.5" font-family="ui-monospace, Consolas, monospace" text-anchor="middle" fill="#64748b">${p.label}</text>
            <text x="${sx(p.idx).toFixed(1)}" y="${(sy(p.rate) - 8).toFixed(1)}" font-size="9" font-family="ui-monospace, Consolas, monospace" text-anchor="middle" fill="#0f766e" font-weight="600">${p.rate.toFixed(2)}%</text>`).join('')}`;
}

function drawKrdChart(rows) {
    const svg = $('#krd-chart');
    const maxV = Math.max(0.1, ...rows.map(r => Math.abs(Number(r.effectiveDuration)))) * 1.18;
    const padX = 52, padY = 20, w = 640 - padX - 24, h = 195 - padY - 26;
    const step = w / (rows.length || 1);
    const barW = Math.min(34, step * 0.56);
    svg.innerHTML = `
        <defs>
            <linearGradient id="barGrad" x1="0" y1="0" x2="0" y2="1">
                <stop offset="0%" stop-color="#1d4ed8"/>
                <stop offset="100%" stop-color="#163e7a"/>
            </linearGradient>
        </defs>
        ${gridAndYAxis(padX, padY, w, h, 0, maxV, 2)}
        <line x1="${padX}" y1="${padY + h}" x2="${padX + w}" y2="${padY + h}" stroke="#cbd5e1"/>
        <line x1="${padX}" y1="${padY}" x2="${padX}" y2="${padY + h}" stroke="#cbd5e1"/>
        ${rows.map((r, i) => {
            const val = Number(r.effectiveDuration);
            const bh = (Math.abs(val) / maxV) * (h - 4);
            const x = padX + i * step + (step - barW) / 2;
            const y = padY + h - bh;
            return `<rect x="${x.toFixed(1)}" y="${y.toFixed(1)}" width="${barW.toFixed(1)}" height="${bh.toFixed(1)}" fill="url(#barGrad)" rx="2">
                <title>${r.tenor}: KRD=${val.toFixed(6)}, DV01=${Number(r.dv01Per100).toFixed(6)}</title></rect>
                <text x="${(x + barW / 2).toFixed(1)}" y="${padY + h + 15}" font-size="9.5" font-family="ui-monospace, Consolas, monospace" text-anchor="middle" fill="#64748b">${r.tenor}</text>
                ${val >= 0.005 ? `<text x="${(x + barW / 2).toFixed(1)}" y="${(y - 5).toFixed(1)}" font-size="9" font-family="ui-monospace, Consolas, monospace" text-anchor="middle" fill="#0f172a" font-weight="600">${val.toFixed(2)}</text>` : ''}`;
        }).join('')}`;
}

// 3. Demand Elasticity
let demandModels = {};
let demandSeriesCache = {};
async function loadDemandModels() {
    demandModels = await api('/api/v1/demand/models');
    const sel = $('#demand-select');
    sel.innerHTML = Object.keys(demandModels).map(id => `<option value="${id}">${id}</option>`).join('');
    sel.addEventListener('change', renderDemandModel);
    await renderDemandModel();
}

async function renderDemandModel() {
    const id = $('#demand-select').value;
    const m = demandModels[id];
    if (!m) return;
    if (!demandSeriesCache[id]) {
        demandSeriesCache[id] = await api(`/api/v1/demand/series/${encodeURIComponent(id)}`);
    }
    const series = demandSeriesCache[id];
    $('#demand-stats').innerHTML = `
        <div class="kpi kpi-primary"><span class="kpi-label">Elasticity (beta)</span><span class="kpi-val">${m.elasticity.value.toFixed(4)}</span><span class="kpi-note">SE ${m.elasticity.standardError.toFixed(4)}</span></div>
        <div class="kpi kpi-primary"><span class="kpi-label">95% CI</span><span class="kpi-val">[${m.elasticity.lower.toFixed(3)}, ${m.elasticity.upper.toFixed(3)}]</span><span class="kpi-note">Student-t df=${m.degreesOfFreedom}</span></div>
        <div class="kpi kpi-primary"><span class="kpi-label">R-Squared</span><span class="kpi-val">${m.rSquared !== null ? m.rSquared.toFixed(4) : '—'}</span><span class="kpi-note">Adj ${m.adjustedRSquared !== null ? m.adjustedRSquared.toFixed(4) : '—'}</span></div>
        <div class="kpi"><span class="kpi-label">t / p-Value</span><span class="kpi-val">${m.tStatistic.toFixed(2)}</span><span class="kpi-note">p=${m.pValue.toExponential(2)}</span></div>
        <div class="kpi"><span class="kpi-label">Durbin-Watson</span><span class="kpi-val">${m.durbinWatson !== null ? m.durbinWatson.toFixed(3) : '—'}</span><span class="kpi-note">Smearing ${m.smearingFactor.toFixed(4)}</span></div>
        <div class="kpi"><span class="kpi-label">Sample</span><span class="kpi-val">${m.sampleSize} obs</span><span class="kpi-note">${m.origin}</span></div>`;
    $('#demand-warnings').innerHTML = (m.warnings || [])
        .map(w => `<span class="badge badge-warn" style="margin:0 6px 4px 0">${w}</span>`).join('');
    $('#demand-eq').textContent = `ln(Q) = ${m.intercept.value.toFixed(3)} + (${m.elasticity.value.toFixed(4)}) * ln(P)`;
    drawDemandChart(m, series.observations);
}

function drawDemandChart(m, observations) {
    const svg = $('#demand-chart');
    const padX = 56, padY = 28, w = 640 - padX - 24, h = 320 - padY - 30;
    const pts = observations.map(o => ({
        id: o.observationId,
        p: o.price,
        q: o.quantity,
        x: Math.log(o.price),
        y: Math.log(o.quantity)
    }));
    const minX = Math.min(...pts.map(p => p.x)), maxX = Math.max(...pts.map(p => p.x));
    const y0 = m.intercept.value + m.elasticity.value * minX;
    const y1 = m.intercept.value + m.elasticity.value * maxX;
    const allY = [...pts.map(p => p.y), y0, y1];
    const minY = Math.min(...allY) - 0.04, maxY = Math.max(...allY) + 0.04;
    const sx = x => padX + ((x - minX) / (maxX - minX || 1)) * w;
    const sy = y => padY + h - ((y - minY) / (maxY - minY || 1)) * h;
    svg.innerHTML = `
        ${gridAndYAxis(padX, padY, w, h, minY, maxY, 2)}
        <line x1="${padX}" y1="${padY + h}" x2="${padX + w}" y2="${padY + h}" stroke="#cbd5e1"/>
        <line x1="${padX}" y1="${padY}" x2="${padX}" y2="${padY + h}" stroke="#cbd5e1"/>
        <line x1="${sx(minX).toFixed(1)}" y1="${sy(y0).toFixed(1)}" x2="${sx(maxX).toFixed(1)}" y2="${sy(y1).toFixed(1)}" stroke="#b91c1c" stroke-width="2.2"/>
        ${pts.map(p => `<circle cx="${sx(p.x).toFixed(1)}" cy="${sy(p.y).toFixed(1)}" r="4.1" fill="#163e7a" fill-opacity="0.88" stroke="#ffffff" stroke-width="1.2">
            <title>${p.id}: P=${p.p.toFixed(2)}, Q=${p.q.toFixed(2)}</title></circle>`).join('')}
        <text x="${padX + w / 2}" y="${padY + h + 20}" font-size="10" font-family="ui-monospace, Consolas, monospace" text-anchor="middle" fill="#64748b">ln(P) [${minX.toFixed(3)} to ${maxX.toFixed(3)}]</text>
        <g transform="translate(${padX + 12}, 10)">
            <circle cx="5" cy="6" r="3.6" fill="#163e7a"/>
            <text x="14" y="9.5" font-size="10" fill="#1e293b">Synthetic Observations</text>
            <line x1="140" y1="6" x2="156" y2="6" stroke="#b91c1c" stroke-width="2.2"/>
            <text x="162" y="9.5" font-size="10" fill="#991b1b" font-weight="600">OLS Regression Fit</text>
        </g>`;
}

// 4. Batch, Benchmarks & Audit Replay
async function runBatch() {
    try {
        const count = Number($('#batch-count').value || 500);
        const threads = Number($('#batch-threads').value || 8);
        const recordAudit = $('#batch-audit-check').checked;
        const res = await api('/api/v1/batch/price', {
            method: 'POST',
            body: JSON.stringify({ syntheticCount: count, threads, verifyInvariants: true, recordAudit })
        });
        $('#b-count').textContent = `${res.succeededCount} / ${res.totalCount}`;
        $('#b-tput').textContent = `${fmt(res.throughputBondsPerSec, 1)} /sec`;
        $('#b-time').textContent = `${fmt(res.elapsedMs, 2)} ms`;
        $('#b-dirty').textContent = fmt(res.totalDirtyNotional, 2);
        $('#b-dv01').textContent = fmt(res.totalDv01Amount, 2);
        $('#b-fail').textContent = res.failedCount;
        $('#batch-table tbody').innerHTML = res.items.map(r => `
            <tr>
                <td>${r.index}</td>
                <td class="mono">${r.taskId}</td>
                <td class="mono">${r.bondId}</td>
                <td>${r.succeeded ? '<span class="badge badge-ok">PASS</span>' : '<span class="badge badge-warn">ERR</span>'}</td>
                <td class="num">${fmt(r.cleanPer100, 6)}</td>
                <td class="num">${fmt(r.dirtyPer100, 6)}</td>
                <td class="num">${fmt(r.modifiedDuration, 4)}</td>
                <td class="num">${fmt(r.dv01Per100, 4)}</td>
            </tr>`).join('');
        if (recordAudit) {
            await refreshAudit();
        }
    } catch (e) {
        showStatus(e.message);
    }
}

async function runBenchmark() {
    try {
        const r = await api('/api/v1/benchmark?count=1000');
        $('#bm-1t').textContent = `${fmt(r.singleThreadThroughput, 1)} /sec`;
        $('#bm-nt').textContent = `${fmt(r.parallelThroughput, 1)} /sec`;
        $('#bm-spd').textContent = `${r.speedup.toFixed(2)}x (${r.parallelThreads}T)`;
        $('#bm-plat').textContent = `${r.priceP50Us.toFixed(1)} / ${r.priceP99Us.toFixed(1)} us`;
        $('#bm-srate').textContent = `${fmt(r.solveThroughput, 1)} /sec`;
        $('#bm-slat').textContent = `${r.solveP50Us.toFixed(1)} / ${r.solveP99Us.toFixed(1)} us`;
        $('#bench-env').textContent =
            `JDK ${r.environment.javaVersion} · ${r.environment.osName} ${r.environment.osArch} · ${r.environment.availableProcessors} CPUs · Sample=${r.sampleSize} synthetic bonds`;
    } catch (e) {
        showStatus(e.message);
    }
}

async function verifyReplay(auditId) {
    try {
        const res = await api(`/api/v1/audit/${encodeURIComponent(auditId)}/replay`, { method: 'POST' });
        const msg = `Replay ${res.auditId.slice(0, 8)}… (${res.bondId}): Verified=${res.verified ? 'PASS' : 'FAIL'} | InputHash=${res.inputHashMatches ? 'MATCH' : 'MISMATCH'} | OutputHash=${res.outputHashMatches ? 'MATCH' : 'MISMATCH'} | Replayed Clean/100=${fmt(res.replayedCleanPer100, 8)}`;
        const banner = $('#replay-banner');
        banner.textContent = msg;
        banner.className = `alert ${res.verified ? 'alert-ok' : ''} mono small mb-10`;
        showStatus(msg, res.verified);
    } catch (e) {
        showStatus(e.message);
    }
}

async function refreshAudit() {
    try {
        const rows = await api('/api/v1/audit?limit=25');
        $('#ctx-audits').textContent = `H2 SHA-256 (${rows.length} recent)`;
        const tbody = $('#audit-table tbody');
        if (!rows.length) {
            tbody.innerHTML = '<tr><td colspan="9" class="empty">No audit records yet. Price a bond to record an entry.</td></tr>';
            return;
        }
        tbody.innerHTML = rows.map(r => `
            <tr>
                <td class="mono">${r.recordedAt.replace('T', ' ').slice(0, 19)}</td>
                <td class="mono">${r.operation}</td>
                <td class="mono">${r.bondId}</td>
                <td class="num">${fmt(r.cleanPer100, 8)}</td>
                <td class="num">${fmt(r.yieldOrSpread, 6)}</td>
                <td>${r.invariantPassed ? '<span class="badge badge-ok">PASS</span>' : 'FAIL'}</td>
                <td class="mono" title="${r.inputHash}">${r.inputHash.slice(0, 12)}…</td>
                <td class="mono" title="${r.outputHash}">${r.outputHash.slice(0, 12)}…</td>
                <td><button type="button" class="btn btn-secondary btn-xs btn-replay" data-id="${r.auditId}">Verify Replay</button></td>
            </tr>`).join('');
        $$('.btn-replay').forEach(btn => {
            btn.addEventListener('click', () => withBusy(btn, 'Verifying…', () => verifyReplay(btn.dataset.id)));
        });
    } catch (e) {
        showStatus(e.message);
    }
}

$('#btn-price').addEventListener('click', (e) => withBusy(e.target, 'Pricing…', runPrice));
$('#btn-solve').addEventListener('click', (e) => withBusy(e.target, 'Solving…', runSolveYield));
$('#btn-curve-price').addEventListener('click', (e) => withBusy(e.target, 'Evaluating…', runCurvePrice));
$('#btn-batch').addEventListener('click', (e) => withBusy(e.target, 'Running…', runBatch));
$('#btn-benchmark').addEventListener('click', (e) => withBusy(e.target, 'Benchmarking…', runBenchmark));
$('#btn-refresh-audit').addEventListener('click', (e) => withBusy(e.target, 'Refreshing…', refreshAudit));
$('#btn-demand-compare').addEventListener('click', (e) => withBusy(e.target, 'Simulating…', async () => {
    try {
        const res = await api('/api/v1/demand/compare', {
            method: 'POST',
            body: JSON.stringify({
                instrumentId: $('#demand-select').value,
                baselinePrice: Number($('#dem-p0').value),
                scenarioPrice: Number($('#dem-p1').value)
            })
        });
        $('#demand-compare-out').textContent =
            `Price move ${(res.priceChangeFraction * 100).toFixed(2)}% -> Projected quantity shift ${(res.quantityChangeFraction * 100).toFixed(2)}% (95% slope band: ${((res.ratioLower - 1) * 100).toFixed(2)}% to ${((res.ratioUpper - 1) * 100).toFixed(2)}%)`;
    } catch (err) {
        showStatus(err.message);
    }
}));

// Boot
(async function init() {
    try {
        const [health, samples] = await Promise.all([
            api('/api/v1/health'),
            api('/api/v1/samples')
        ]);
        $('#health-pill').innerHTML = `<span class="status-dot" aria-hidden="true"></span>${health.engine} · JDK ${health.javaVersion} · ${health.status}`;
        $('#ctx-calendar').textContent = health.calendarId;
        $('#ctx-curve').textContent = health.curveSnapshotId;
        drawZeroCurve(samples.curveSnapshot);
        await loadDemandModels();
        await runPrice();
        await runCurvePrice();
        await runBatch();
    } catch (e) {
        showStatus(e.message);
    }
})();
