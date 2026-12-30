export interface UserProfile {
  school: string;
  studentNo: string;
  department: string;
  grade: string;
  title: string;
  teacherNo: string;
}

export interface UserInfo {
  id: number;
  username: string;
  realName: string;
  userType: string;
  email: string;
  avatarUrl: string;
  profile: UserProfile;
}

export interface LoginData {
  token: string;
  user: UserInfo;
}
