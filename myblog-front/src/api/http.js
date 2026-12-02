import axios from 'axios'

export const http = axios.create({ baseURL: 'http://localhost:8080' })

export async function getData(url, config) {
    const { data: body } = await http.get(url, config)
    if (body.code !== 0) throw new Error(body.message || '请求失败')
    return body.data
}

// 新增：提交/更新通用处理
export function unwrap(body) {
    if (body.code !== 0) throw new Error(body.message || '操作失败')
    return body.data
}