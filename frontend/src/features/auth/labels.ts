import type { Locale } from '@/shared/i18n'

export interface AuthLabels {
  title: string
  subtitle: string
  signInTab: string
  registerTab: string
  email: string
  password: string
  fullName: string
  phone: string
  phoneOptional: string
  vehicle: string
  vehicleBicycle: string
  vehicleEbike: string
  vehicleMotorcycle: string
  showPassword: string
  hidePassword: string
  signingIn: string
  signIn: string
  createCourierAccount: string
  creatingAccount: string
  loginInvalid: string
  loginFailed: string
  registrationConflict: string
  registrationFailed: string
  courierOnlyNote: string
  registrationSuccess: string
  emailPlaceholder: string
  namePlaceholder: string
  phonePlaceholder: string
  passwordHint: string
  accountCreated: string
}

export const authLabels: Record<Locale, AuthLabels> = {
  en: {
    title: 'Sign in to QuickBite',
    subtitle: 'Use your account to enter the operations workspace for your role.',
    signInTab: 'Sign in',
    registerTab: 'Courier registration',
    email: 'Email',
    password: 'Password',
    fullName: 'Full name',
    phone: 'Phone',
    phoneOptional: 'Optional',
    vehicle: 'Delivery vehicle',
    vehicleBicycle: 'Bicycle',
    vehicleEbike: 'E-bike',
    vehicleMotorcycle: 'Motorcycle',
    showPassword: 'Show password',
    hidePassword: 'Hide password',
    signingIn: 'Signing in...',
    signIn: 'Sign in',
    createCourierAccount: 'Create courier account',
    creatingAccount: 'Creating account...',
    loginInvalid: 'The email or password is incorrect.',
    loginFailed: 'Sign-in failed. Check the connection and try again.',
    registrationConflict: 'This email is already registered.',
    registrationFailed: 'Registration failed. Check the form and try again.',
    courierOnlyNote: 'Self-service registration is currently available for couriers only.',
    registrationSuccess: 'Courier account created.',
    emailPlaceholder: 'name@example.com',
    namePlaceholder: 'Your full name',
    phonePlaceholder: '+86 138 0000 0000',
    passwordHint: 'Use 8 to 72 characters.',
    accountCreated: 'Account ready',
  },
  zh: {
    title: '登录 QuickBite',
    subtitle: '使用账号进入对应角色的运营工作台。',
    signInTab: '登录',
    registerTab: '骑手注册',
    email: '邮箱',
    password: '密码',
    fullName: '姓名',
    phone: '联系电话',
    phoneOptional: '选填',
    vehicle: '配送车型',
    vehicleBicycle: '自行车',
    vehicleEbike: '电动车',
    vehicleMotorcycle: '摩托车',
    showPassword: '显示密码',
    hidePassword: '隐藏密码',
    signingIn: '正在登录...',
    signIn: '登录',
    createCourierAccount: '创建骑手账号',
    creatingAccount: '正在创建账号...',
    loginInvalid: '邮箱或密码不正确。',
    loginFailed: '登录失败，请检查网络后重试。',
    registrationConflict: '该邮箱已经注册。',
    registrationFailed: '注册失败，请检查表单后重试。',
    courierOnlyNote: '当前自助注册仅开放骑手账号。',
    registrationSuccess: '骑手账号已创建。',
    emailPlaceholder: 'name@example.com',
    namePlaceholder: '请输入姓名',
    phonePlaceholder: '+86 138 0000 0000',
    passwordHint: '密码长度为 8 至 72 个字符。',
    accountCreated: '账号已就绪',
  },
}
