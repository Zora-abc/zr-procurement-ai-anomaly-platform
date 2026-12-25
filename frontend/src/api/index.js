import axios from 'axios'
import { ElMessage } from 'element-plus'

const request = axios.create({ baseURL: '/api', timeout: 60000 })

request.interceptors.request.use(cfg => {
  const token = localStorage.getItem('zr_token')
  if (token) cfg.headers.Authorization = 'Bearer ' + token
  return cfg
})

request.interceptors.response.use(
  resp => {
    const data = resp.data
    if (data && typeof data === 'object' && 'code' in data) {
      if (data.code === 200) return data.data
      ElMessage.error(data.message || '请求失败')
      if (data.code === 401) {
        localStorage.removeItem('zr_token')
        location.href = '/login'
      }
      return Promise.reject(data)
    }
    return data
  },
  err => {
    const msg = err.response?.data?.message || err.message || '网络异常'
    ElMessage.error(msg)
    return Promise.reject(err)
  }
)

export const api = {
  login: data => request.post('/auth/login', data),
  dashboard: () => request.get('/dashboard/overview'),
  importTemplate: () => request.get('/import/template', { responseType: 'blob' }),
  importUpload: formData => request.post('/import/upload', formData),
  importBatches: () => request.get('/import/batches'),
  aiPreview: question => request.post('/ai/query/preview', { question }),
  aiConfirm: previewToken => request.post('/ai/query/confirm', { previewToken }),
  anomalyList: params => request.get('/anomaly/list', { params }),
  anomalyDetail: id => request.get('/anomaly/detail/' + id),
  anomalyTransition: (id, data) => request.post('/anomaly/' + id + '/transition', data),
  schemaMeta: () => request.get('/schema/meta'),
  download: (url, params, filename) => request.get(url, { params, responseType: 'blob' }).then(blob => {
    const a = document.createElement('a')
    a.href = URL.createObjectURL(blob)
    a.download = filename
    a.click()
    URL.revokeObjectURL(a.href)
  })
}

export default request
