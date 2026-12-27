<script setup>
import { computed, ref } from 'vue'
import { ImagePlus, X } from 'lucide-vue-next'

const props = defineProps({
  modelValue: { type: Array, default: () => [] },
  disabled: Boolean,
})
const emit = defineEmits(['update:modelValue', 'busy'])
const fileInput = ref(null)
const busy = ref(false)
const locked = computed(() => busy.value || props.disabled)
const error = ref('')
const maxPhotos = 6
const supportedTypes = ['image/jpeg', 'image/png', 'image/webp']

async function preparePhoto(file) {
  if (!supportedTypes.includes(file.type)) {
    throw new Error('请选择 JPG、PNG 或 WebP 格式的图片')
  }
  if (file.size > 10 * 1024 * 1024) {
    throw new Error('单张图片不能超过 10 MB')
  }

  const source = URL.createObjectURL(file)
  try {
    const image = new Image()
    image.src = source
    await image.decode()
    const scale = Math.min(1, 1600 / Math.max(image.naturalWidth, image.naturalHeight))
    const canvas = document.createElement('canvas')
    canvas.width = Math.max(1, Math.round(image.naturalWidth * scale))
    canvas.height = Math.max(1, Math.round(image.naturalHeight * scale))
    const context = canvas.getContext('2d')
    if (!context) throw new Error('无法处理图片，请换一张重试')
    context.fillStyle = '#ffffff'
    context.fillRect(0, 0, canvas.width, canvas.height)
    context.drawImage(image, 0, 0, canvas.width, canvas.height)
    return { id: crypto.randomUUID(), name: file.name, url: canvas.toDataURL('image/jpeg', 0.85) }
  } finally {
    URL.revokeObjectURL(source)
  }
}

async function selectPhotos(event) {
  const files = Array.from(event.target.files || [])
  event.target.value = ''
  if (!files.length) return
  error.value = ''
  const remaining = maxPhotos - props.modelValue.length
  if (files.length > remaining) {
    error.value = `最多添加 ${maxPhotos} 张照片，本次还可添加 ${remaining} 张`
    return
  }

  busy.value = true
  emit('busy', true)
  try {
    // Commit the batch together so a failed image never leaves half a selection.
    const photos = []
    for (const file of files) photos.push(await preparePhoto(file))
    emit('update:modelValue', [...props.modelValue, ...photos])
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '图片读取失败，请重试'
  } finally {
    busy.value = false
    emit('busy', false)
  }
}

function removePhoto(id) {
  emit('update:modelValue', props.modelValue.filter(photo => photo.id !== id))
  error.value = ''
}
</script>

<template>
  <div class="product-photo-picker" :aria-busy="busy">
    <input
      ref="fileInput"
      class="photo-file-input"
      type="file"
      accept="image/jpeg,image/png,image/webp"
      multiple
      aria-label="选择商品照片"
      :disabled="locked"
      @change="selectPhotos"
    />
    <div v-if="modelValue.length" class="photo-preview-grid">
      <div v-for="(photo, index) in modelValue" :key="photo.id" class="photo-preview">
        <img :src="photo.url" :alt="`商品照片 ${index + 1}：${photo.name}`" />
        <span v-if="index === 0" class="photo-cover-label">封面</span>
        <button
          type="button"
          :aria-label="`删除第 ${index + 1} 张照片`"
          :disabled="locked"
          @click="removePhoto(photo.id)"
        ><X :size="16" /></button>
      </div>
    </div>
    <button
      v-if="modelValue.length < maxPhotos"
      type="button"
      class="upload-box photo-add-button"
      :disabled="locked"
      @click="fileInput?.click()"
    >
      <ImagePlus :size="26" />
      <strong>{{ busy ? '正在处理照片…' : modelValue.length ? '继续添加照片' : '添加商品图片' }}</strong>
      <span>最多 6 张 · JPG / PNG / WebP · 每张不超过 10 MB</span>
    </button>
    <p v-if="modelValue.length" class="photo-help">已选 {{ modelValue.length }} / 6 张，第一张作为商品封面。</p>
    <p v-if="error" class="photo-error" role="alert">{{ error }}</p>
  </div>
</template>
