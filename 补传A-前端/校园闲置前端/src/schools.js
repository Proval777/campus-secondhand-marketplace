// Schools offered as convenient starting points. Users can enter any other
// school or campus through the same fields.
import { reactive } from 'vue'

export const schools = reactive([
  { name: '安徽信息工程学院', campuses: ['新芜校区', '文津校区'] },
  { name: '安徽师范大学', campuses: ['花津校区', '赭山校区', '天门山校区'] },
  { name: '安徽工程大学', campuses: ['本部校区', '国际工程师学院校区'] },
  { name: '合肥工业大学', campuses: ['屯溪路校区', '翡翠湖校区', '宣城校区'] },
])

export function updateSchools(options) {
  schools.splice(0, schools.length, ...options)
}

export function defaultCampus(school) {
  return schools.find(item => item.name === school)?.campuses[0] || ''
}
