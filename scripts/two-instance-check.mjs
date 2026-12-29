import WebSocket from 'ws';

// Patient listens on instance 1, doctor acts on instance 2. Needs Node 22+.
const A = 'http://localhost:8081'
const B = 'http://localhost:8082'

async function call(base, path, { token, method = 'POST', body } = {}) {
  const res = await fetch(base + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token && { Authorization: `Bearer ${token}` }),
    },
    body: body && JSON.stringify(body),
  })
  const text = await res.text()
  if (!res.ok) throw new Error(`${method} ${path}: ${res.status} ${text}`)
  try { return JSON.parse(text) } catch { return text }
}

const stamp = Date.now()
const doctorLogin = { email: `doc${stamp}@test.local`, password: 'secret123' }
const patientLogin = { email: `pat${stamp}@test.local`, password: 'secret123' }

await call(A, '/api/doctors/register', { body: { name: 'Dr Demo', ...doctorLogin } })
await call(A, '/api/patient/register', { body: { name: 'Demo', age: 30, ...patientLogin } })
const doctor = await call(B, '/api/doctors/login', { body: doctorLogin })
const patient = await call(A, '/api/patient/login', { body: patientLogin })
await call(B, '/api/doctors/live', { method: 'PATCH', token: doctor.token })
const booking = await call(A, '/api/appointments/book', {
  token: patient.token, body: { doctorId: doctor.doctorId },
})

const socket = new WebSocket(A.replace('http', 'ws') + '/ws/websocket')
const send = (command, headers) =>
  socket.send(command + '\n' + Object.entries(headers).map(([k, v]) => `${k}:${v}`).join('\n') + '\n\n\0')

const fail = setTimeout(() => {
  console.error('FAIL: no update arrived on instance 1')
  process.exit(1)
}, 10000)

socket.onopen = () => send('CONNECT', {
  'accept-version': '1.2', 'heart-beat': '0,0', Authorization: `Bearer ${patient.token}`,
})
socket.onmessage = async ({ data }) => {
  const frame = String(data)
  if (frame.startsWith('CONNECTED')) {
    send('SUBSCRIBE', { id: '0', destination: `/topic/stats/${patient.patientId}` })
    await new Promise((r) => setTimeout(r, 500))
    await call(B, `/api/doctors/appointments/${booking.appointmentId}/status`, {
      method: 'PUT', token: doctor.token, body: { status: 'ACCEPTED' },
    })
  } else if (frame.startsWith('MESSAGE') && frame.includes('"yourToken":1')) {
    console.log('PASS: change on instance 2 reached the patient on instance 1')
    clearTimeout(fail)
    socket.close()
  }
}
