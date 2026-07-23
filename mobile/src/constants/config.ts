// API 网关地址：端口 8000，路由前缀 /api/{service}/**
// 通过环境变量 API_BASE_URL 覆盖（需配合 react-native-config 或 babel 内联环境变量插件）。
export const API_BASE_URL: string =
  (process.env.API_BASE_URL as string | undefined) || 'http://localhost:8000';

export const STORAGE_KEYS = {
  ACCESS_TOKEN: 'wordbuddy.accessToken',
  REFRESH_TOKEN: 'wordbuddy.refreshToken',
  USER: 'wordbuddy.user',
} as const;

// 等保合规提示：
// 1. 生产环境必须启用 HTTPS 并实施 TLS 证书固定 (Certificate Pinning)，
//    防止中间人攻击抓包窃取 JWT。
// 2. JWT access token 15min 过期，refresh token 7d 过期。
// 3. 所有写请求需附带 X-Idempotency-Key 头，并使用 HMAC-SHA256 请求签名。
export const SECURITY_NOTES = {
  tlsPinningRequired: true,
  jwtAccessTtl: '15min',
  jwtRefreshTtl: '7d',
  requestSigning: 'HMAC-SHA256',
} as const;
