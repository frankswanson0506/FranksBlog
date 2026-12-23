import { createRouter, createWebHistory } from 'vue-router'
import ArticleList from '../views/ArticleList.vue'
import ArticleCreate from '../views/ArticleCreate.vue'
import ArticleDetail from '../views/ArticleDetail.vue'
import ArticleEdit from '../views/ArticleEdit.vue'
import ExperienceTimeline from '../views/ExperienceTimeline.vue'
import RagAsk from '../views/RagAsk.vue'

const routes = [
    { path: '/', component: ArticleList },
    { path: '/create', component: ArticleCreate },
    { path: '/detail/:id', component: ArticleDetail },
    { path: '/edit/:id', component: ArticleEdit },
    { path: '/experience', component: ExperienceTimeline },
    { path: '/ask', component: RagAsk },
]

export default createRouter({ history: createWebHistory(), routes })