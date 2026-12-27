<script setup>
import { computed, useId } from 'vue'
import { schools } from './schools'

const props = defineProps({ modelValue: { type: Object, required: true } })
const emit = defineEmits(['update:modelValue'])
const fieldId = useId()
const customOption = '__custom__'
const knownSchool = computed(() => schools.find(item => item.name === props.modelValue.school))
const schoolChoice = computed(() => knownSchool.value?.name || customOption)
const campuses = computed(() => knownSchool.value?.campuses || [])
const campusChoice = computed(() => campuses.value.includes(props.modelValue.campus)
  ? props.modelValue.campus
  : customOption)

function updateFields(fields) {
  emit('update:modelValue', { ...props.modelValue, ...fields })
}

function selectSchool(event) {
  const school = schools.find(item => item.name === event.target.value)
  updateFields({ school: school?.name || '', campus: school?.campuses[0] || '' })
}

function selectCampus(event) {
  updateFields({ campus: event.target.value === customOption ? '' : event.target.value })
}
</script>

<template>
  <div class="school-campus-fields">
    <label :for="fieldId + '-school'">所在学校</label>
    <select :id="fieldId + '-school'" :value="schoolChoice" @change="selectSchool">
      <option v-for="school in schools" :key="school.name" :value="school.name">{{ school.name }}</option>
      <option :value="customOption">其他学校 / 手动填写</option>
    </select>
    <label v-if="schoolChoice === customOption" class="custom-campus-field">
      学校名称
      <input
        :value="modelValue.school"
        autocomplete="organization"
        maxlength="80"
        placeholder="请输入学校全称"
        @input="updateFields({ school: $event.target.value })"
      />
    </label>
    <label :for="fieldId + '-campus'">所在校区</label>
    <select v-if="knownSchool" :id="fieldId + '-campus'" :value="campusChoice" @change="selectCampus">
      <option v-for="campus in campuses" :key="campus" :value="campus">{{ campus }}</option>
      <option :value="customOption">其他校区 / 手动填写</option>
    </select>
    <input
      v-else
      :id="fieldId + '-campus'"
      :value="modelValue.campus"
      maxlength="80"
      placeholder="请输入校区名称"
      @input="updateFields({ campus: $event.target.value })"
    />
    <label v-if="knownSchool && campusChoice === customOption" class="custom-campus-field">
      校区名称
      <input
        :value="modelValue.campus"
        maxlength="80"
        placeholder="请输入校区名称"
        @input="updateFields({ campus: $event.target.value })"
      />
    </label>
  </div>
</template>
