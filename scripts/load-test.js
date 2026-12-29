// Load test for the local two-instance setup: docker compose up --build -d
// Run: k6 run scripts/load-test.js      Options: -e QUEUE=100 -e VUS=50
import http from 'k6/http'
import ws from 'k6/ws'
import { sleep } from 'k6'
import { Trend, Rate } from 'k6/metrics'

const BASE = __ENV.BASE_URL || 'http://localhost:8080'
const VUS = Number(__ENV.VUS || 50)
const QUEUE = Number(__ENV.QUEUE || 20) // patients already waiting for the probed doctor
const DOCTORS = 5

const bookMs = new Trend('book_ms', true)
const acceptMs = new Trend('accept_ms', true)
const statusMs = new Trend('status_ms', true)
const pushMs = new Trend('push_ms', true) // doctor clicks accept -> patient gets the update
const errors = new Rate('errors')

export const options = {
  setupTimeout: '5m',
  summaryTrendStats: ['count', 'med', 'p(95)', 'p(99)', 'max'],
  scenarios: {
    traffic: {
      executor: 'ramping-vus',
      exec: 'traffic',
      startVUs: 1,
      stages: [
        { duration: '30s', target: Math.ceil(VUS / 5) },
        { duration: '1m', target: Math.ceil(VUS / 2) },
        { duration: '1m', target: VUS },
        { duration: '30s', target: 0 },
      ],
    },
    live: { executor: 'constant-vus', exec: 'live', vus: 1, duration: '3m' },
  },
  thresholds: { errors: ['rate<0.01'] },
}

function call(method, path, token, body) {
  const headers = { 'Content-Type': 'application/json' }
  if (token) headers.Authorization = `Bearer ${token}`
  return http.request(method, BASE + path, body ? JSON.stringify(body) : null, { headers })
}

function must(res, what) {
  if (res.status < 200 || res.status >= 300) {
    throw new Error(`${what}: ${res.status} ${res.body}`)
  }
  return res
}

// Records the result; returns true if it worked
function ok(res, trend) {
  errors.add(res.status !== 200)
  if (res.status === 200 && trend) trend.add(res.timings.duration)
  return res.status === 200
}

export function setup() {
  const run = Date.now()
  const account = (kind, i) => ({ email: `${kind}${i}-${run}@load.test`, password: 'secret123' })

  // doctors[0] is used only by the live probe and has the long queue
  const doctors = []
  for (let i = 0; i <= DOCTORS; i++) {
    const login = account('doc', i)
    must(call('POST', '/api/doctors/register', null, { name: `Load ${i}`, ...login }), 'register doctor')
    const doctor = must(call('POST', '/api/doctors/login', null, login), 'doctor login').json()
    must(call('PATCH', '/api/doctors/live', doctor.token), 'go live')
    doctors.push({ id: doctor.doctorId, token: doctor.token })
  }

  // One patient per VU (VU ids can reach VUS + 1), one for the probe, and the waiting ones
  const patients = []
  for (let i = 0; i < VUS + 2 + QUEUE; i++) {
    const login = account('pat', i)
    must(call('POST', '/api/patient/register', null, { name: 'Load', age: 30, ...login }), 'register patient')
    const patient = must(call('POST', '/api/patient/login', null, login), 'patient login').json()
    patients.push({ id: patient.patientId, token: patient.token })
  }

  for (const patient of patients.splice(VUS + 2)) {
    const booking = must(call('POST', '/api/appointments/book', patient.token, { doctorId: doctors[0].id }), 'book')
    must(call('PUT', `/api/doctors/appointments/${booking.json('appointmentId')}/status`,
      doctors[0].token, { status: 'ACCEPTED' }), 'accept')
  }
  return { doctors, patients }
}

export function traffic({ doctors, patients }) {
  const patient = patients[__VU - 1]
  const doctor = doctors[1 + (__VU % DOCTORS)]

  const booking = call('POST', '/api/appointments/book', patient.token, { doctorId: doctor.id })
  if (!ok(booking, bookMs)) return sleep(1)
  const id = booking.json('appointmentId')

  if (ok(call('PUT', `/api/doctors/appointments/${id}/status`, doctor.token, { status: 'ACCEPTED' }), acceptMs)) {
    for (let i = 0; i < 5; i++) {
      ok(call('GET', `/api/queue/status/${id}`, patient.token), statusMs)
      sleep(1)
    }
  }
  ok(call('PUT', `/api/appointments/${id}/cancel`, patient.token))
}

export function live({ doctors, patients }) {
  const patient = patients[patients.length - 1]
  const doctor = doctors[0]

  const booking = call('POST', '/api/appointments/book', patient.token, { doctorId: doctor.id })
  if (!ok(booking)) return sleep(1)
  const id = booking.json('appointmentId')

  let started = 0
  let received = false
  ws.connect(BASE.replace('http', 'ws') + '/ws/websocket', {}, (socket) => {
    const send = (command, headers) =>
      socket.send(command + '\n' + Object.entries(headers).map(([k, v]) => `${k}:${v}`).join('\n') + '\n\n\0')

    socket.on('open', () => send('CONNECT', {
      'accept-version': '1.2', 'heart-beat': '0,0', Authorization: `Bearer ${patient.token}`,
    }))
    socket.on('message', (frame) => {
      if (frame.startsWith('CONNECTED')) {
        send('SUBSCRIBE', { id: '0', destination: `/topic/stats/${patient.id}` })
        socket.setTimeout(() => {
          started = Date.now()
          ok(call('PUT', `/api/doctors/appointments/${id}/status`, doctor.token, { status: 'ACCEPTED' }))
        }, 300)
      } else if (started && frame.startsWith('MESSAGE') && /"yourToken":[1-9]/.test(frame)) {
        pushMs.add(Date.now() - started)
        received = true
        socket.close()
      }
    })
    socket.setTimeout(() => socket.close(), 10000)
  })
  errors.add(!received) // no update within 10 seconds counts as a failure

  ok(call('PUT', `/api/appointments/${id}/cancel`, patient.token))
  sleep(2)
}
